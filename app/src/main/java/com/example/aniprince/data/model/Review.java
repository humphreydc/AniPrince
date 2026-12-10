package com.example.aniprince.data.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.IgnoreExtraProperties;

/**
 * Document products/{productId}/reviews/{buyerUid}: a buyer's 1 to 5 star rating and comment, allowed
 * once the product was in one of their completed orders. One review per buyer per product.
 */
@IgnoreExtraProperties
public class Review {

    @DocumentId
    private String id;
    private String buyerId;
    private String buyerName;
    private long rating;
    private String comment;
    private String orderId;
    private Timestamp createdAt;
    private Timestamp updatedAt;

    public Review() {
        // Required by the Firestore object mapper.
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getBuyerId() { return buyerId; }
    public void setBuyerId(String buyerId) { this.buyerId = buyerId; }
    public String getBuyerName() { return buyerName; }
    public void setBuyerName(String buyerName) { this.buyerName = buyerName; }
    public long getRating() { return rating; }
    public void setRating(long rating) { this.rating = rating; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }
    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }
    public Timestamp getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Timestamp updatedAt) { this.updatedAt = updatedAt; }
}
