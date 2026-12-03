package com.example.aniprince.data.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.IgnoreExtraProperties;
import com.google.firebase.firestore.ServerTimestamp;

/**
 * Document carts/{buyerUid}/items/{productId}. Holds only the product and quantity; prices are
 * always read fresh from the product at checkout.
 */
@IgnoreExtraProperties
public class CartItem {

    @DocumentId
    private String id;
    private String productId;
    private String farmerId;
    private long quantityHundredths;
    @ServerTimestamp
    private Timestamp addedAt;
    @ServerTimestamp
    private Timestamp updatedAt;

    public CartItem() {
        // Required by the Firestore object mapper.
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getProductId() {
        return productId;
    }

    public void setProductId(String productId) {
        this.productId = productId;
    }

    public String getFarmerId() {
        return farmerId;
    }

    public void setFarmerId(String farmerId) {
        this.farmerId = farmerId;
    }

    public long getQuantityHundredths() {
        return quantityHundredths;
    }

    public void setQuantityHundredths(long quantityHundredths) {
        this.quantityHundredths = quantityHundredths;
    }

    public Timestamp getAddedAt() {
        return addedAt;
    }

    public void setAddedAt(Timestamp addedAt) {
        this.addedAt = addedAt;
    }

    public Timestamp getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Timestamp updatedAt) {
        this.updatedAt = updatedAt;
    }
}
