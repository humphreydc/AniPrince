package com.example.aniprince.data.domain;

import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.error.ErrorCode;
import com.example.aniprince.data.model.Actor;
import com.example.aniprince.data.model.FulfillmentMethod;
import com.example.aniprince.data.model.OrderStatus;
import com.example.aniprince.data.model.TransactionType;

/**
 * Who may move an order from one status to another (same table as firestore.rules). Buyers cancel
 * while the order is pending or accepted; the association's staff do the rest, mostly on the
 * website. SYSTEM is the pending time limit running out.
 */
public final class OrderTransitions {

    /** What a status change does to stock. */
    public enum StockEffect { NONE, COMMIT_SALE, RELEASE, RETURN_TO_STOCK }

    private OrderTransitions() {
    }

    public static void check(OrderStatus from, OrderStatus to, Actor actor, FulfillmentMethod fulfillment) {
        boolean staff = actor == Actor.STAFF;
        boolean allowed = switch (from) {
            case PENDING -> switch (to) {
                case ACCEPTED, REJECTED -> staff;
                case CANCELLED -> true;
                default -> false;
            };
            case ACCEPTED -> switch (to) {
                case OUT_FOR_DELIVERY -> staff && fulfillment == FulfillmentMethod.DELIVERY;
                case READY_FOR_PICKUP -> staff && fulfillment == FulfillmentMethod.PICKUP;
                case CANCELLED -> actor != Actor.FARMER;
                default -> false;
            };
            case OUT_FOR_DELIVERY, READY_FOR_PICKUP ->
                    (to == OrderStatus.COMPLETED || to == OrderStatus.CANCELLED) && staff;
            case REJECTED, CANCELLED, COMPLETED -> false;
        };
        if (!allowed) {
            throw new AppException(ErrorCode.INVALID_TRANSITION, from == OrderStatus.PENDING || from == OrderStatus.ACCEPTED
                    ? "This order can't be changed that way"
                    : "This order can no longer be cancelled here. Contact the association.");
        }
    }

    public static StockEffect stockEffect(OrderStatus from, OrderStatus to) {
        if (from == OrderStatus.PENDING) {
            return switch (to) {
                case ACCEPTED -> StockEffect.COMMIT_SALE;
                case REJECTED, CANCELLED -> StockEffect.RELEASE;
                default -> StockEffect.NONE;
            };
        }
        return to == OrderStatus.CANCELLED ? StockEffect.RETURN_TO_STOCK : StockEffect.NONE;
    }

    /** The transaction record written for a status change. */
    public static TransactionType recordFor(OrderStatus to) {
        return switch (to) {
            case ACCEPTED -> TransactionType.ORDER_ACCEPTED;
            case REJECTED -> TransactionType.ORDER_REJECTED;
            case CANCELLED -> TransactionType.ORDER_CANCELLED;
            case OUT_FOR_DELIVERY -> TransactionType.ORDER_OUT_FOR_DELIVERY;
            case READY_FOR_PICKUP -> TransactionType.ORDER_READY_FOR_PICKUP;
            case COMPLETED -> TransactionType.ORDER_COMPLETED;
            case PENDING -> TransactionType.ORDER_PLACED;
        };
    }

    public static boolean needsReason(OrderStatus to) {
        return to == OrderStatus.REJECTED || to == OrderStatus.CANCELLED;
    }

    /** Buyers may cancel until the order is out for delivery or ready for pickup. */
    public static boolean buyerCanCancel(OrderStatus s) {
        return s == OrderStatus.PENDING || s == OrderStatus.ACCEPTED;
    }
}
