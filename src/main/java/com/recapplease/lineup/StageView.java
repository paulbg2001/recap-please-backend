package com.recapplease.lineup;

record StageView(Long id, String name, StageType type, double lat, double lng, int radiusMeters, String sponsor) {

    static StageView of(Stage stage) {
        return new StageView(stage.getId(), stage.getName(), stage.getType(), stage.getLat(), stage.getLng(),
                stage.getRadiusMeters(), stage.getSponsor());
    }
}
