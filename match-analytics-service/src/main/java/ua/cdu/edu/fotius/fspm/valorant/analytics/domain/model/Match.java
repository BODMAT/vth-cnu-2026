package ua.cdu.edu.fotius.fspm.valorant.analytics.domain.model;

import ua.cdu.edu.fotius.fspm.valorant.analytics.domain.exception.DomainException;

import java.util.UUID;

public class Match {

    private final String id;
    private final String rosterId;
    private final String playerId;
    private final String mapName;
    private final MatchScore score;
    private final PlayerStats stats;
    private final RatingChange rating;

    public Match(String id, String rosterId, String playerId, String mapName,
                 MatchScore score, PlayerStats stats, RatingChange rating) {
        if (mapName == null || mapName.isBlank()) {
            throw new DomainException("INVALID_MAP_NAME", "Map name is required");
        }
        this.id = id;
        this.rosterId = rosterId;
        this.playerId = playerId;
        this.mapName = mapName;
        this.score = score;
        this.stats = stats;
        this.rating = rating;
    }

    public static Match create(String rosterId, String playerId, String mapName,
                               MatchScore score, PlayerStats stats, RatingChange rating) {
        return new Match(UUID.randomUUID().toString(), rosterId, playerId, mapName, score, stats, rating);
    }

    public String getId() { return id; }
    public String getRosterId() { return rosterId; }
    public String getPlayerId() { return playerId; }
    public String getMapName() { return mapName; }
    public MatchScore getScore() { return score; }
    public PlayerStats getStats() { return stats; }
    public RatingChange getRating() { return rating; }
}
