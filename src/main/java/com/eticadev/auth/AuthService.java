package com.eticadev.auth;

import com.eticadev.auth.dto.AuthResponse;
import com.eticadev.auth.dto.LoginRequest;
import com.eticadev.auth.dto.RegisterRequest;
import com.eticadev.auth.dto.UserResponse;
import com.eticadev.common.ApiException;
import com.eticadev.legal.AceptacionLegalEntity;
import com.eticadev.legal.AceptacionLegalRepository;
import com.eticadev.legal.LegalDocumentIntegrity;
import com.eticadev.legal.LegalDocumentStatus;
import com.eticadev.legal.LegalPublicationConfig;
import com.eticadev.legal.LegalVersionEntity;
import com.eticadev.legal.LegalVersionRepository;
import com.eticadev.legal.RegistroPrivacidadEntity;
import com.eticadev.legal.RegistroPrivacidadRepository;
import com.eticadev.users.UserEntity;
import com.eticadev.users.UserMapper;
import com.eticadev.users.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Casos de uso de autenticacion. Todo lo que modifica BD es transaccional. */
@Service
@Transactional
public class AuthService {

    private static final String TERMINOS = "terminos";
    private static final String PRIVACIDAD = "privacidad";
    private static final String ACTIVA = "activa";

    private final UserRepository users;
    private final AuthSessionRepository sessions;
    private final LegalVersionRepository legalVersions;
    private final AceptacionLegalRepository aceptaciones;
    private final RegistroPrivacidadRepository registros;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokens;
    private final LoginAttemptLimiter limiter;
    private final AuthSessionRevoker revoker;
    private final UserMapper userMapper;
    private final Clock clock;
    private final LegalPublicationConfig publicacion;
    private final DemoAccountPolicy demoCuentas;

    public AuthService(UserRepository users, AuthSessionRepository sessions,
                       LegalVersionRepository legalVersions, AceptacionLegalRepository aceptaciones,
                       RegistroPrivacidadRepository registros, PasswordEncoder passwordEncoder,
                       TokenService tokens, LoginAttemptLimiter limiter, AuthSessionRevoker revoker,
                       UserMapper userMapper, Clock clock, LegalPublicationConfig publicacion,
                       DemoAccountPolicy demoCuentas) {
        this.users = users;
        this.sessions = sessions;
        this.legalVersions = legalVersions;
        this.aceptaciones = aceptaciones;
        this.registros = registros;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
        this.limiter = limiter;
        this.revoker = revoker;
        this.userMapper = userMapper;
        this.clock = clock;
        this.publicacion = publicacion;
        this.demoCuentas = demoCuentas;
    }

    public UserResponse register(RegisterRequest request) {
        String correo = normalizar(request.email());
        demoCuentas.validar(correo);
        if (users.findByCorreoNormalizado(correo).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_REGISTERED",
                    "Ya existe una cuenta con ese correo.");
        }
        LegalVersionEntity terminos = versionVigente(request.legal().termsVersionId(), TERMINOS);
        LegalVersionEntity aviso = versionVigente(request.legal().privacyNoticeVersionId(), PRIVACIDAD);
        if (Optional.ofNullable(request.legal().optionalConsents()).orElse(List.of()).stream().findAny().isPresent()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "No hay finalidades opcionales configuradas en esta versión.");
        }

        Instant ahora = clock.instant();
        OffsetDateTime fecha = OffsetDateTime.from(ahora.atOffset(ZoneOffset.UTC));
        UserEntity usuario = new UserEntity();
        usuario.id = UUID.randomUUID();
        usuario.nombre = request.name().trim();
        usuario.correoNormalizado = correo;
        usuario.correoOriginal = request.email().trim();
        usuario.edadDeclarada = request.age();
        usuario.passwordHash = passwordEncoder.encode(request.password());
        usuario.fechaCreacion = fecha;
        usuario.fechaActualizacion = fecha;
        usuario.estadoCuenta = ACTIVA;
        users.save(usuario);

        AceptacionLegalEntity aceptacion = new AceptacionLegalEntity();
        aceptacion.id = UUID.randomUUID();
        aceptacion.usuarioId = usuario.id;
        aceptacion.documentoVersionId = terminos.id;
        aceptacion.fechaAceptacion = fecha;
        aceptacion.metodoAceptacion = "registro";
        aceptaciones.save(aceptacion);

        registrarEvento(usuario.id, aviso.id, "aviso_presentado", ahora, "registro:" + usuario.id + ":presentado");
        registrarEvento(usuario.id, aviso.id, "aviso_lectura_confirmada", ahora, "registro:" + usuario.id + ":leido");
        return userMapper.toResponse(usuario);
    }

    public AuthResponse login(LoginRequest request, String cabeceraPlataforma, String userAgent) {
        String correo = normalizar(request.email());
        limiter.verificar(correo);
        UserEntity usuario = users.findByCorreoNormalizado(correo).orElse(null);
        if (usuario == null || !passwordEncoder.matches(request.password(), usuario.passwordHash)) {
            limiter.registrarFallo(correo);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Credenciales inválidas.");
        }
        if (!ACTIVA.equals(usuario.estadoCuenta)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_RESTRICTED",
                    "La cuenta no está disponible.");
        }
        limiter.limpiar(correo);
        return emitirSesion(usuario, plataforma(cabeceraPlataforma, userAgent));
    }

    public AuthResponse refresh(String refreshToken) {
        String hash = tokens.hashRefreshToken(refreshToken);
        Instant ahora = clock.instant();

        // 1) Comprobacion sin lock. Si el token ya se uso, revocar la familia en transaccion
        //    independiente: mantener el lock aquí bloquearia a la transaccion que revoca.
        AuthSessionEntity encontrada = sessions.findByRefreshTokenHash(hash)
                .orElseThrow(this::noAutorizado);
        if (encontrada.fechaRevocacion != null
                || ahora.isAfter(encontrada.fechaExpiracion.toInstant())
                || ahora.isAfter(encontrada.fechaExpiracionFamilia.toInstant())) {
            revoker.revocarFamilia(encontrada.familiaId, "reutilizacion");
            throw noAutorizado();
        }

        // 2) Solo para rotar, adquirir bloqueo de fila y reverificar bajo lock.
        AuthSessionEntity sesion = sessions.findByHashForUpdate(hash)
                .orElseThrow(this::noAutorizado);
        if (sesion.fechaRevocacion != null
                || ahora.isAfter(sesion.fechaExpiracion.toInstant())
                || ahora.isAfter(sesion.fechaExpiracionFamilia.toInstant())) {
            throw noAutorizado();
        }
        UserEntity usuario = users.findById(sesion.usuarioId).orElseThrow(this::noAutorizado);
        if (!ACTIVA.equals(usuario.estadoCuenta)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_RESTRICTED",
                    "La cuenta no está disponible.");
        }

        sesion.revocar(ahora, "rotacion");
        String nuevoRefresh = tokens.newRefreshToken();
        AuthSessionEntity rotada = nuevaSesion(usuario.id, sesion.familiaId, sesion.plataforma,
                tokens.hashRefreshToken(nuevoRefresh), ahora, sesion.fechaExpiracionFamilia.toInstant());
        sessions.save(rotada);
        return new AuthResponse(tokens.issueAccessToken(usuario.id, rotada.id), nuevoRefresh,
                "Bearer", tokens.expiresInSeconds(), userMapper.toResponse(usuario));
    }

    public void logout(UUID sessionId) {
        AuthSessionEntity sesion = sessions.findById(sessionId).orElseThrow(this::noAutorizado);
        if (sesion.fechaRevocacion == null) {
            sesion.revocar(clock.instant(), "logout");
        }
    }

    private AuthResponse emitirSesion(UserEntity usuario, String plataforma) {
        Instant ahora = clock.instant();
        UUID familia = UUID.randomUUID();
        String refresh = tokens.newRefreshToken();
        AuthSessionEntity sesion = nuevaSesion(usuario.id, familia, plataforma,
                tokens.hashRefreshToken(refresh), ahora, ahora.plus(java.time.Duration.ofDays(7)));
        sessions.save(sesion);
        return new AuthResponse(tokens.issueAccessToken(usuario.id, sesion.id), refresh,
                "Bearer", tokens.expiresInSeconds(), userMapper.toResponse(usuario));
    }

    private AuthSessionEntity nuevaSesion(UUID usuarioId, UUID familia, String plataforma,
                                          String hash, Instant ahora, Instant finFamilia) {
        AuthSessionEntity sesion = new AuthSessionEntity();
        sesion.id = UUID.randomUUID();
        sesion.usuarioId = usuarioId;
        sesion.familiaId = familia;
        sesion.refreshTokenHash = hash;
        sesion.plataforma = plataforma;
        OffsetDateTime creacion = OffsetDateTime.from(ahora.atOffset(ZoneOffset.UTC));
        sesion.fechaCreacion = creacion;
        // La vigencia del token nunca puede superar la caducidad absoluta de la familia (CHECK v6).
        Instant expiracionToken = ahora.plus(java.time.Duration.ofDays(7));
        if (expiracionToken.isAfter(finFamilia)) {
            expiracionToken = finFamilia;
        }
        sesion.fechaExpiracion = OffsetDateTime.from(expiracionToken.atOffset(ZoneOffset.UTC));
        sesion.fechaExpiracionFamilia = OffsetDateTime.from(finFamilia.atOffset(ZoneOffset.UTC));
        sesion.fechaUltimoUso = creacion;
        return sesion;
    }

    private LegalVersionEntity versionVigente(UUID id, String tipoEsperado) {
        if (!publicacion.publicacionHabilitada()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "LEGAL_NOT_PUBLISHED",
                    "Publicación legal bloqueada: faltan datos de aprobación "
                            + String.join(", ", publicacion.faltantes()) + ".");
        }
        LegalVersionEntity version = legalVersions.findById(id).orElseThrow(() -> new ApiException(
                HttpStatus.CONFLICT, "STALE_LEGAL_DOCUMENT", "El documento legal no es vigente."));
        LegalDocumentStatus estado = LegalDocumentIntegrity.estado(version.contenido, version.versionDocumento);
        boolean permitido = switch (estado) {
            case DEMO -> publicacion.permitirDemo();
            case BORRADOR -> publicacion.permitirBorradores();
            case PUBLICADO -> true;
        };
        if (!tipoEsperado.equals(version.tipoDocumento) || !version.activo || !permitido) {
            throw new ApiException(HttpStatus.CONFLICT, "STALE_LEGAL_DOCUMENT",
                    "El documento legal no es vigente.");
        }
        return version;
    }

    private void registrarEvento(UUID usuarioId, UUID documentoId, String tipo,
                                 Instant fecha, String clave) {
        RegistroPrivacidadEntity evento = new RegistroPrivacidadEntity();
        evento.id = UUID.randomUUID();
        evento.usuarioId = usuarioId;
        evento.documentoVersionId = documentoId;
        evento.finalidad = null;
        evento.tipoEvento = tipo;
        evento.canal = "app";
        evento.metodo = "pantalla_registro";
        evento.fechaEvento = OffsetDateTime.from(fecha.atOffset(ZoneOffset.UTC));
        evento.claveIdempotencia = clave;
        registros.save(evento);
    }

    private String normalizar(String correo) {
        return correo.trim().toLowerCase(Locale.ROOT);
    }

    private String plataforma(String cabecera, String userAgent) {
        if (cabecera != null && (cabecera.equalsIgnoreCase("android") || cabecera.equalsIgnoreCase("web"))) {
            return cabecera.toLowerCase(Locale.ROOT);
        }
        // El contrato no define una cabecera de plataforma: se infiere del User-Agent y se documenta
        // la convencion X-Client-Platform: android|web para el BFF y la app nativa.
        if (userAgent != null && userAgent.toLowerCase(Locale.ROOT).contains("android")) {
            return "android";
        }
        return "web";
    }

    private ApiException noAutorizado() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                "Sesión inválida o credenciales incorrectas.");
    }
}
