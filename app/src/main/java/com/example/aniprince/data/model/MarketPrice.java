package com.example.aniprince.data.model;

import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.IgnoreExtraProperties;

/**
 * Document marketPrices/{id}, one of two kinds:
 * <ul>
 * <li>Entered by co-op staff: what the co-op pays for one commodity (coopPriceCentavos) next to a
 * public reference price (DA Bantay Presyo or PSA). asOf is the ISO date of the reference.</li>
 * <li>Copied from the PSA every week by the server (ids "psa-..."): kind RETAIL (market price buyers
 * pay) or FARMGATE (what traders pay farmers), for the month in period ("2026-10"), with the price
 * of the month before (previousPeriod) and the place it is for (location). No coop price.</li>
 * </ul>
 * referencePriceCentavos is null when no reference price was published for the commodity.
 */
@IgnoreExtraProperties
public class MarketPrice {

    @DocumentId
    private String id;
    private String commodity;
    private Category category;
    private Unit unit;
    private Long coopPriceCentavos;
    private Long referencePriceCentavos;
    private String referenceSource;
    private String asOf;
    /** RETAIL or FARMGATE for PSA prices; null for prices entered by staff. Text, not an enum, so new kinds can't break the list. */
    private String kind;
    private String period;
    private Long previousReferencePriceCentavos;
    private String previousPeriod;
    private String location;

    public static final String RETAIL = "RETAIL";
    public static final String FARMGATE = "FARMGATE";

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

    public Long getCoopPriceCentavos() {
        return coopPriceCentavos;
    }

    public void setCoopPriceCentavos(Long coopPriceCentavos) {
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

    public String getKind() {
        return kind;
    }

    public void setKind(String kind) {
        this.kind = kind;
    }

    public String getPeriod() {
        return period;
    }

    public void setPeriod(String period) {
        this.period = period;
    }

    public Long getPreviousReferencePriceCentavos() {
        return previousReferencePriceCentavos;
    }

    public void setPreviousReferencePriceCentavos(Long previousReferencePriceCentavos) {
        this.previousReferencePriceCentavos = previousReferencePriceCentavos;
    }

    public String getPreviousPeriod() {
        return previousPeriod;
    }

    public void setPreviousPeriod(String previousPeriod) {
        this.previousPeriod = previousPeriod;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }
}
