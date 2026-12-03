package com.example.aniprince.data.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.IgnoreExtraProperties;
import java.util.ArrayList;
import java.util.List;

/**
 * Embedded in users/{uid} for farmers. Self-declared at sign-up: with no admin, the attestation
 * and RSBSA number are what the farmer vouches for. Products can only be listed in
 * producedCategories.
 */
@IgnoreExtraProperties
public class FarmProfile {

    private String farmName;
    private String barangay;
    private String municipality;
    private String province;
    private String rsbsaNumber;
    private Double farmSizeHectares;
    private List<Category> producedCategories = new ArrayList<>();
    private boolean producerAttestation;
    private Timestamp attestedAt;

    public FarmProfile() {
        // Required by the Firestore object mapper.
    }

    public String getFarmName() {
        return farmName;
    }

    public void setFarmName(String farmName) {
        this.farmName = farmName;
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

    public String getRsbsaNumber() {
        return rsbsaNumber;
    }

    public void setRsbsaNumber(String rsbsaNumber) {
        this.rsbsaNumber = rsbsaNumber;
    }

    public Double getFarmSizeHectares() {
        return farmSizeHectares;
    }

    public void setFarmSizeHectares(Double farmSizeHectares) {
        this.farmSizeHectares = farmSizeHectares;
    }

    public List<Category> getProducedCategories() {
        return producedCategories;
    }

    public void setProducedCategories(List<Category> producedCategories) {
        this.producedCategories = producedCategories;
    }

    public boolean isProducerAttestation() {
        return producerAttestation;
    }

    public void setProducerAttestation(boolean producerAttestation) {
        this.producerAttestation = producerAttestation;
    }

    public Timestamp getAttestedAt() {
        return attestedAt;
    }

    public void setAttestedAt(Timestamp attestedAt) {
        this.attestedAt = attestedAt;
    }
}
