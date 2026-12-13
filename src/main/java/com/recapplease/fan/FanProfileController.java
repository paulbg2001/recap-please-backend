package com.recapplease.fan;

import jakarta.validation.constraints.Size;
import java.security.Principal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** The fan's own profile: asked at the first login, changed later in My Profile. Who it is comes from the token. */
@RestController
class FanProfileController {

    private final FanProfiles profiles;

    FanProfileController(FanProfiles profiles) {
        this.profiles = profiles;
    }

    record ProfileRequest(@Size(max = 200) String favouriteArtist, @Size(max = 100) String instagram, @Size(max = 100) String tiktok) {
    }

    @GetMapping("/api/profile/me")
    FanProfiles.View mine(Principal user) {
        return profiles.of(user.getName());
    }

    @PutMapping("/api/profile/me")
    FanProfiles.View save(@RequestBody ProfileRequest request, Principal user) {
        return profiles.save(user.getName(), request.favouriteArtist(), request.instagram(), request.tiktok());
    }
}
