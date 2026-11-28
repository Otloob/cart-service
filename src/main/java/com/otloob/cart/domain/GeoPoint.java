package com.otloob.cart.domain;

/** A latitude/longitude point. */
public record GeoPoint(double lat, double lng) {

    private static final double EARTH_RADIUS_M = 6_371_000;

    public GeoPoint {
        if (lat < -90 || lat > 90) throw new IllegalArgumentException("lat out of range: " + lat);
        if (lng < -180 || lng > 180) throw new IllegalArgumentException("lng out of range: " + lng);
    }

    /** Straight-line (haversine) distance in meters. Good enough for MVP delivery tiers. */
    public int distanceMetersTo(GeoPoint other) {
        double dLat = Math.toRadians(other.lat - lat);
        double dLng = Math.toRadians(other.lng - lng);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat)) * Math.cos(Math.toRadians(other.lat))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return (int) Math.round(2 * EARTH_RADIUS_M * Math.asin(Math.sqrt(a)));
    }
}
