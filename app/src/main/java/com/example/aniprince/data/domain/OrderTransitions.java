package com.example.aniprince.data.domain;

import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.error.ErrorCode;
import com.example.aniprince.data.model.Actor;
import com.example.aniprince.data.model.FulfillmentMethod;
import com.example.aniprince.data.model.OrderStatus;
import com.example.aniprince.data.model.TransactionType;

/**
 * Who may move an order from one status to another.
 *
 * <pre>
 * PENDING ──farmer──▶ ACCEPTED ──farmer──▶ OUT_FOR_DELIVERY ──farmer/buyer──▶ COMPLETED
 *    │                   │    └──farmer──▶ READY_FOR_PICKUP ──farmer──────▶ COMPLETED
 *    ├──farmer──▶ REJECTED
 *    └──buyer/system──▶ CANCELLED ◀──farmer── ACCEPTED, OUT_FOR_DELIVERY, READY_FOR_PICKUP
 * </pre>
 */
public final class OrderTransitions {

    /** What a status change does to stock. */
    public enum StockEffect { NONE, COMMIT_SALE, RELEASE, RETURN_TO_STOCK }

    private OrderTransitions() {
    }

    public static void check(OrderStatus from, OrderStatus to, Actor actor, FulfillmentMethod fulfillment) {
        boolean farmer = actor == Actor.FARMER;
        boolean allowed = switch (from) {
            case PENDING -> switch (to) {
                case ACCEPTED, REJECTED -> farmer;
                case CANCELLED -> actor == Actor.BUYER || actor == Actor.SYSTEM;
                default -> false;
            };
            case ACCEPTED -> switch (to) {
                case OUT_FOR_DELIVERY -> farmer && fulfillment == FulfillmentMethod.DELIVERY;
                case READY_FOR_PICKUP -> farmer && fulfillment == FulfillmentMethod.PICKUP;
                case CANCELLED -> farmer;
                default -> false;
            };
            case OUT_FOR_DELIVERY -> (to == OrderStatus.COMPLETED && (farmer || actor == Actor.BUYER))
                    || (to == OrderStatus.CANCELLED && farmer);
            case READY_FOR_PICKUP -> (to == OrderStatus.COMPLETED || to == OrderStatus.CANCELLED) && farmer;
            case REJECTED, CANCELLED, COMPLETED -> false;
        };
        if (!allowed) {
            throw new AppException(ErrorCode.INVALID_TRANSITION,
                    "A " + actor.name().toLowerCase() + " cannot move an order from "
                            + from + " to " + to);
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

    /** The transaction record written for a status change, or null when none is needed. */
    public static TransactionType recordFor(OrderStatus to) {
        return switch (to) {
            case ACCEPTED -> TransactionType.ORDER_ACCEPTED;
            case REJECTED -> TransactionType.ORDER_REJECTED;
            case CANCELLED -> TransactionType.ORDER_CANCELLED;
            case COMPLETED -> TransactionType.ORDER_COMPLETED;
            default -> null;
        };
    }

    public static boolean needsReason(OrderStatus to) {
        return to == OrderStatus.REJECTED || to == OrderStatus.CANCELLED;
    }
}
