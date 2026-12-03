package com.example.aniprince.data.model;

import com.google.firebase.firestore.IgnoreExtraProperties;

/**
 * Embedded in users/{uid} for business buyers.
 */
@IgnoreExtraProperties
public class BusinessProfile {

    private String businessName;
    private BusinessType businessType;
    private String registrationNumber;
    private String contactPerson;

    public BusinessProfile() {
        // Required by the Firestore object mapper.
    }

    public String getBusinessName() {
        return businessName;
    }

    public void setBusinessName(String businessName) {
        this.businessName = businessName;
    }

    public BusinessType getBusinessType() {
        return businessType;
    }

    public void setBusinessType(BusinessType businessType) {
        this.businessType = businessType;
    }

    public String getRegistrationNumber() {
        return registrationNumber;
    }

    public void setRegistrationNumber(String registrationNumber) {
        this.registrationNumber = registrationNumber;
    }

    public String getContactPerson() {
        return contactPerson;
    }

    public void setContactPerson(String contactPerson) {
        this.contactPerson = contactPerson;
    }
}
