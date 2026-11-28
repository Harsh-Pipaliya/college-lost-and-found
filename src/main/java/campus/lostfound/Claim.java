package campus.lostfound;

public record Claim(long id, long itemId, String itemTitle, long claimantId, String claimantName,
                    String evidence, ClaimStatus status) {}
