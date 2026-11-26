package ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model;

import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.exception.DomainException;

public record MatchScore(boolean isWin, int roundMargin) {

    public MatchScore {
        if (roundMargin < 1 || roundMargin > 13) {
            throw new DomainException("INVALID_ROUND_MARGIN", "roundMargin must be between 1 and 13");
        }
    }

    public String result() {
        return isWin ? "WIN" : "LOSS";
    }
}
