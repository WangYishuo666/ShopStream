package com.shopstream.product;

/**
 * NEW FILE - outcome of one reservation attempt.
 */
public record ReservationResult(Status status, String orderId, String reason) {

    public enum Status {
        RESERVED,
        REJECTED,
        DUPLICATE
    }

    public static ReservationResult reserved(String orderId) {
        return new ReservationResult(Status.RESERVED, orderId, null);
    }

    public static ReservationResult rejected(String orderId, String reason) {
        return new ReservationResult(Status.REJECTED, orderId, reason);
    }

    public static ReservationResult duplicate(String orderId) {
        return new ReservationResult(Status.DUPLICATE, orderId, "order already processed");
    }
}
