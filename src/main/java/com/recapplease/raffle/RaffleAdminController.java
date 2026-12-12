package com.recapplease.raffle;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.ContentDisposition;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Prizes and draws, for the organizer only (SecurityConfig). */
@RestController
@RequestMapping("/api/admin")
class RaffleAdminController {

    private final PrizeService prizes;
    private final RaffleService raffle;

    RaffleAdminController(PrizeService prizes, RaffleService raffle) {
        this.prizes = prizes;
        this.raffle = raffle;
    }

    record AdminPrize(long id, String name, String description, String sponsor, int quantity, boolean active,
            int sort, String imageUrl) {

        static AdminPrize of(Prize p) {
            return new AdminPrize(p.getId(), p.getName(), p.getDescription(), p.getSponsor(), p.getQuantity(),
                    p.isActive(), p.getSort(), p.imageUrl());
        }
    }

    record OrderRequest(@NotNull List<@NotNull Long> ids) {
    }

    record SettingsRequest(@NotNull Boolean open, LocalDateTime closesAt) {
    }

    record Settings(boolean open, LocalDateTime closesAt) {
    }

    record DrawRequest(Long seed) {
    }

    @GetMapping("/prizes")
    List<AdminPrize> prizes() {
        return prizes.all().stream().map(AdminPrize::of).toList();
    }

    /** prize: JSON part; image: optional PNG or JPEG. */
    @PostMapping(value = "/prizes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    AdminPrize create(@RequestPart("prize") @Valid PrizeRequest prize,
            @RequestPart(value = "image", required = false) MultipartFile image) throws IOException {
        return AdminPrize.of(prizes.create(prize, bytes(image)));
    }

    @PutMapping(value = "/prizes/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    AdminPrize update(@PathVariable long id, @RequestPart("prize") @Valid PrizeRequest prize,
            @RequestPart(value = "image", required = false) MultipartFile image) throws IOException {
        return AdminPrize.of(prizes.update(id, prize, bytes(image)));
    }

    @DeleteMapping("/prizes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable long id) {
        prizes.delete(id);
    }

    @PutMapping("/prizes/order")
    List<AdminPrize> order(@RequestBody @Valid OrderRequest request) {
        return prizes.order(request.ids()).stream().map(AdminPrize::of).toList();
    }

    @PutMapping("/raffle")
    Settings configure(@RequestBody @Valid SettingsRequest request) {
        RaffleSettings saved = raffle.configure(request.open(), request.closesAt());
        return new Settings(saved.isOpen(), saved.getClosesAt());
    }

    @PostMapping("/raffle/draw")
    DrawView draw(@RequestBody(required = false) DrawRequest request) {
        return raffle.draw(request == null ? null : request.seed());
    }

    @GetMapping("/raffle/draws")
    List<DrawView> draws() {
        return raffle.history();
    }

    @GetMapping("/raffle/winners/{id}.csv")
    ResponseEntity<byte[]> winners(@PathVariable("id") long drawId) {
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("winners-" + drawId + ".csv").build().toString())
                .body(raffle.winnersCsv(drawId).getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] bytes(MultipartFile image) throws IOException {
        return image == null || image.isEmpty() ? null : image.getBytes();
    }
}
