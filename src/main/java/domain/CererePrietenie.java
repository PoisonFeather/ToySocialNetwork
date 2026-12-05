package domain;

import java.time.LocalDateTime;

/**
 * Represents a friend request sent from one user to another.
 */
public class CererePrietenie extends Entity<Long> {
    private final Long from;
    private final Long to;
    private FriendRequestStatus status;
    private final LocalDateTime date;

    public CererePrietenie(Long from, Long to, FriendRequestStatus status, LocalDateTime date) {
        this.from = from;
        this.to = to;
        this.status = status;
        this.date = date;
    }

    public Long getFrom() {
        return from;
    }

    public Long getTo() {
        return to;
    }

    public FriendRequestStatus getStatus() {
        return status;
    }

    public void setStatus(FriendRequestStatus status) {
        this.status = status;
    }

    public LocalDateTime getDate() {
        return date;
    }
}