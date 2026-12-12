package com.recapplease.priority;

import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PriorityController {

    private final PriorityAccess access;

    PriorityController(PriorityAccess access) {
        this.access = access;
    }

    /** Gives the fan their code, the same one every time. */
    @PostMapping("/api/priority-access")
    PriorityAccess.Access mine(Principal user) {
        return access.of(user.getName());
    }

    /** The ticket shop, through the organizer: marks the code as used, or says why it can't be. */
    @PostMapping("/api/admin/priority-access/{id}/use")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void use(@PathVariable("id") String code) {
        access.use(code);
    }
}
