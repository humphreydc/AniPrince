package com.example.aniprince.data.model;

import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.IgnoreExtraProperties;

/**
 * Document marketPrices/{id}: what the co-op pays for one commodity next to a public reference
 * price (DA Bantay Presyo or PSA), entered by co-op staff. asOf is the ISO date of the reference.
 * referencePriceCentavos is null when no reference price was published for the commodity.
 */
@IgnoreExtraProperties
public class MarketPrice {

    @DocumentId
    private String id;
    private String commodity;
    private Category category;
    private Unit unit;
    private long coopPriceCentavos;
    private Long referencePriceCentavos;
    private String referenceSource;
    private String asOf;

    public MarketPrice() {
        // Required by the Firestore object mapper.
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getCommodity() {
        return commodity;
    }

    public void setCommodity(String commodity) {
        this.commodity = commodity;
    }

    public Category getCategory() {
        return category;
    }

    public void setCategory(Category category) {
        this.category = category;
    }

    public Unit getUnit() {
        return unit;
    }

    public void setUnit(Unit unit) {
        this.unit = unit;
    }

    public long getCoopPriceCentavos() {
        return coopPriceCentavos;
    }

    public void setCoopPriceCentavos(long coopPriceCentavos) {
        this.coopPriceCentavos = coopPriceCentavos;
    }

    public Long getReferencePriceCentavos() {
        return referencePriceCentavos;
    }

    public void setReferencePriceCentavos(Long referencePriceCentavos) {
        this.referencePriceCentavos = referencePriceCentavos;
    }

    public String getReferenceSource() {
        return referenceSource;
    }

    public void setReferenceSource(String referenceSource) {
        this.referenceSource = referenceSource;
    }

    public String getAsOf() {
        return asOf;
    }

    public void setAsOf(String asOf) {
        this.asOf = asOf;
    }
}
