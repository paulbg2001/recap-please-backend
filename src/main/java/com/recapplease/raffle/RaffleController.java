package com.recapplease.raffle;

import com.recapplease.checkin.WalletView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class RaffleController {

    private final RaffleService service;
    private final PrizeService prizes;

    RaffleController(RaffleService service, PrizeService prizes) {
        this.service = service;
        this.prizes = prizes;
    }

    record EntryRequest(
            @NotBlank @Size(max = 254) @Email(regexp = ".+@.+\\..+") String email,
            @AssertTrue(message = "is required") boolean consent) {

        /** Emails must not end up in a log by accident. */
        @Override
        public String toString() {
            return "EntryRequest[consent=" + consent + "]";
        }
    }

    @GetMapping("/api/raffle")
    RaffleView raffle() {
        return service.view();
    }

    @PostMapping("/api/wallets/{id}/raffle")
    WalletView enter(@PathVariable String id, @RequestBody @Valid EntryRequest request, Principal user) {
        if (!id.matches(WalletView.ID_PATTERN)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid wallet id");
        }
        return service.enter(id, request.email(), user.getName());
    }

    /** Open to anyone: an <img> can't send a token. */
    @GetMapping("/api/prizes/{id}/image")
    ResponseEntity<byte[]> image(@PathVariable long id) {
        Prize prize = prizes.withImage(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(prize.getImageType())).body(prize.getImage());
    }
}
