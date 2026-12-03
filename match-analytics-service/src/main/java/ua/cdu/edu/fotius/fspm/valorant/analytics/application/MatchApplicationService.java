package ua.cdu.edu.fotius.fspm.valorant.analytics.application;

import io.micronaut.http.client.exceptions.HttpClientResponseException;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.exception.DomainException;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model.*;
import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.repository.MatchRepository;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RankCalculatorClient;
import ua.cdu.edu.fotius.fspm.valorant.analytics.infrastructure.client.RosterServiceClient;

import java.util.List;

@Singleton
public class MatchApplicationService {

    private static final Logger log = LoggerFactory.getLogger(MatchApplicationService.class);

    private final MatchRepository matchRepository;
    private final RankCalculatorClient rankClient;
    private final RosterServiceClient rosterClient;

    @Inject
    public MatchApplicationService(MatchRepository matchRepository, RankCalculatorClient rankClient, RosterServiceClient rosterClient) {
        this.matchRepository = matchRepository;
        this.rankClient = rankClient;
        this.rosterClient = rosterClient;
    }

    public Match submitMatch(String rosterId, String playerId, String mapName,
                             MatchScore score, PlayerStats stats, boolean isAfk, String token) {
        // 1. Check roster status (fail-fast)
        checkRosterIsLocked(rosterId, token);

        // 2. Calculate rating
        var rankRes = rankClient.calculateRating(new RankCalculatorClient.RankCalculationRequest(
            score.isWin(), score.roundMargin(), stats.kills(), stats.deaths(), stats.assists(), stats.combatScore(), isAfk
        ));
        log.info("submitMatch - rank calc: deltaRR={}, tierStatus={}", rankRes.deltaRR(), rankRes.tierStatus());
        Match match = Match.create(rosterId, playerId, mapName, score, stats,
            new RatingChange(rankRes.deltaRR(), rankRes.tierStatus()));

        // 3. Archive roster FIRST (outside DB transaction) - if archive fails, no match is persisted
        archiveRoster(rosterId, token);

        // 4. Persist match; on failure compensate: unarchive roster so it can be retried
        try {
            matchRepository.save(match);
        } catch (Exception e) {
            try {
                rosterClient.unarchiveRoster(rosterId, token);
                log.info("submitMatch - compensated: roster {} unarchived", rosterId);
            } catch (Exception ignored) {
                log.warn("submitMatch - compensation failed for roster {}: {}", rosterId, ignored.getMessage());
            }
            throw new DomainException("PERSIST_FAILED", "Failed to persist match: " + e.getMessage());
        }

        log.info("submitMatch - match recorded: matchId={}", match.getId());
        return match;
    }

    public List<Match> getHistory(String playerId) {
        return matchRepository.findByPlayerId(playerId);
    }

    private void checkRosterIsLocked(String rosterId, String token) {
        RosterServiceClient.RosterResponse roster;
        try {
            roster = rosterClient.getRoster(rosterId, token);
        } catch (HttpClientResponseException e) {
            if (e.getStatus().getCode() == 404) {
                throw new DomainException("ROSTER_NOT_FOUND", "Roster not found for roster " + rosterId);
            }
            throw new DomainException("ROSTER_UNAVAILABLE", "Could not verify roster status for roster " + rosterId + ": " + e.getMessage());
        } catch (Exception e) {
            throw new DomainException("ROSTER_UNAVAILABLE", "Could not verify roster status for roster " + rosterId + ": " + e.getMessage());
        }

        if ("ARCHIVED".equals(roster.status())) {
            log.warn("submitMatch - roster {} is ARCHIVED (already submitted), rejecting", rosterId);
            throw new DomainException("MATCH_ALREADY_SUBMITTED", "Match already submitted for roster " + rosterId);
        }
        if (!"LOCKED".equals(roster.status())) {
            log.warn("submitMatch - roster {} is {} (not LOCKED), rejecting", rosterId, roster.status());
            throw new DomainException("ROSTER_NOT_LOCKED",
                "Roster must be LOCKED before match submission (current status: " + roster.status() + ")");
        }
    }

    private void archiveRoster(String rosterId, String token) {
        try {
            rosterClient.archiveRoster(rosterId, token);
            log.info("submitMatch - roster {} archived", rosterId);
        } catch (HttpClientResponseException e) {
            if (e.getStatus().getCode() == 409) {
                log.warn("submitMatch - roster {} already archived (409), client inconsistent", rosterId);
                throw new DomainException("MATCH_ALREADY_SUBMITTED", "Match already submitted for roster " + rosterId);
            }
            log.warn("submitMatch - failed to archive roster {}: {}", rosterId, e.getMessage());
            throw new DomainException("ARCHIVE_FAILED", "Failed to archive roster " + rosterId + ": " + e.getMessage());
        } catch (Exception e) {
            log.warn("submitMatch - failed to archive roster {}: {}", rosterId, e.getMessage());
            throw new DomainException("ARCHIVE_FAILED", "Failed to archive roster " + rosterId + ": " + e.getMessage());
        }
    }
}
