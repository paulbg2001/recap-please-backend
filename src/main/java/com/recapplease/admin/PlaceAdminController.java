package com.recapplease.admin;

import com.recapplease.lineup.PlaceRequest;
import com.recapplease.lineup.Places;
import com.recapplease.lineup.StageView;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Stages, sponsor zones and activations, placed one at a time on the map editor (M1, used by M3). */
@RestController
@RequestMapping("/api/admin/places")
class PlaceAdminController {

    private final Places places;

    PlaceAdminController(Places places) {
        this.places = places;
    }

    @GetMapping
    List<StageView> all() {
        return places.all();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    StageView create(@RequestBody @Valid PlaceRequest place) {
        return places.create(place);
    }

    @PutMapping("/{id}")
    StageView update(@PathVariable long id, @RequestBody @Valid PlaceRequest place) {
        return places.update(id, place);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable long id) {
        places.delete(id);
    }

    @GetMapping("/export.csv")
    ResponseEntity<byte[]> export() {
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"stages.csv\"")
                .body(places.exportCsv().getBytes(StandardCharsets.UTF_8));
    }
}
