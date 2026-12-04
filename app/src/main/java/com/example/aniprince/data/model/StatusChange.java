package com.example.aniprince.data.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.IgnoreExtraProperties;

/**
 * One entry of an order's status history.
 */
@IgnoreExtraProperties
public class StatusChange {

    private OrderStatus from;
    private OrderStatus to;
    private Timestamp at;
    private String actorUid;
    private Actor actor;
    private String note;
    private String by;
    private String byName;
    private String role;
    private String reason;

    public StatusChange() {
        // Required by the Firestore object mapper.
    }

    public OrderStatus getFrom() {
        return from;
    }

    public void setFrom(OrderStatus from) {
        this.from = from;
    }

    public OrderStatus getTo() {
        return to;
    }

    public void setTo(OrderStatus to) {
        this.to = to;
    }

    public Timestamp getAt() {
        return at;
    }

    public void setAt(Timestamp at) {
        this.at = at;
    }

    public String getActorUid() {
        return actorUid;
    }

    public void setActorUid(String actorUid) {
        this.actorUid = actorUid;
    }

    public Actor getActor() {
        return actor;
    }

    public void setActor(Actor actor) {
        this.actor = actor;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public String getBy() {
        return by;
    }

    public void setBy(String by) {
        this.by = by;
    }

    public String getByName() {
        return byName;
    }

    public void setByName(String byName) {
        this.byName = byName;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
