package com.example.aniprince.data.model;

/** Who performed an order action. FARMER is kept so older orders still load. */
public enum Actor {
    BUYER,
    STAFF,
    FARMER,
    SYSTEM;
}
