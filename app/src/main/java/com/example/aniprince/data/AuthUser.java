package com.example.aniprince.data;

import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.error.ErrorCode;
import com.example.aniprince.data.model.Role;

/** The signed-in person: Firebase Auth uid plus the role stored in users/{uid}. */
public record AuthUser(String uid, Role role, String email, String displayName) {

    public AuthUser requireRegistered() {
        if (role == null) {
            throw new AppException(ErrorCode.FORBIDDEN, "Finish registration first");
        }
        return this;
    }

    public AuthUser requireFarmer() {
        if (role != Role.FARMER) {
            throw AppException.forbidden("Only farmers can do this");
        }
        return this;
    }

    public AuthUser requireCourier() {
        if (role != Role.COURIER) {
            throw AppException.forbidden("Only couriers can do this");
        }
        return this;
    }

    public AuthUser requireStaff() {
        if (role == null || !role.isStaff()) {
            throw AppException.forbidden("Only association staff can do this");
        }
        return this;
    }

    public AuthUser requireBuyer() {
        if (role == null || !role.isBuyer()) {
            throw AppException.forbidden("Only customers can do this");
        }
        return this;
    }
}
