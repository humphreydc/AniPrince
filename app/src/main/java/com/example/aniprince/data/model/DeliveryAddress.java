package com.example.aniprince.data.model;

import com.google.firebase.firestore.IgnoreExtraProperties;

/**
 * Copy of an Address frozen inside an order, so editing an address never changes where a past
 * order went.
 */
@IgnoreExtraProperties
public class DeliveryAddress {

    private String label;
    private String recipientName;
    private String phone;
    private String street;
    private String barangay;
    private String municipality;
    private String province;
    private String postalCode;
    private String notes;

    public DeliveryAddress() {
        // Required by the Firestore object mapper.
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public String getRecipientName() {
        return recipientName;
    }

    public void setRecipientName(String recipientName) {
        this.recipientName = recipientName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getStreet() {
        return street;
    }

    public void setStreet(String street) {
        this.street = street;
    }

    public String getBarangay() {
        return barangay;
    }

    public void setBarangay(String barangay) {
        this.barangay = barangay;
    }

    public String getMunicipality() {
        return municipality;
    }

    public void setMunicipality(String municipality) {
        this.municipality = municipality;
    }

    public String getProvince() {
        return province;
    }

    public void setProvince(String province) {
        this.province = province;
    }

    public String getPostalCode() {
        return postalCode;
    }

    public void setPostalCode(String postalCode) {
        this.postalCode = postalCode;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public static DeliveryAddress copyOf(Address a) {
        DeliveryAddress d = new DeliveryAddress();
        d.setLabel(a.getLabel());
        d.setRecipientName(a.getRecipientName());
        d.setPhone(a.getPhone());
        d.setStreet(a.getStreet());
        d.setBarangay(a.getBarangay());
        d.setMunicipality(a.getMunicipality());
        d.setProvince(a.getProvince());
        d.setPostalCode(a.getPostalCode());
        d.setNotes(a.getNotes());
        return d;
    }
}
