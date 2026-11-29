package com.eticadev.content;

import com.eticadev.content.dto.RulesResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Reglas publicadas por el servidor (D02-D09); el cliente no las calcula. */
@Service
public class RulesService {

    private final String ruleVersion;

    public RulesService(@Value("${eticadev.rules.version:v1}") String ruleVersion) {
        this.ruleVersion = ruleVersion;
    }

    public RulesResponse rules() {
        return new RulesResponse(
                4, 4,
                new RulesResponse.ScoringRule(5, 4),
                new RulesResponse.ScoringRule(8, 6),
                new RulesResponse.ScoringRule(5, 4),
                new RulesResponse.ScoringRule(6, 6),
                new RulesResponse.ScoringRule(5, 4),
                new RulesResponse.EnergyRules(4, 21600, 1, 0, 0, true),
                new RulesResponse.RewardRules(100, 200, 20, "GAME_TYPE_AND_SCOPE"),
                ruleVersion);
    }
}
