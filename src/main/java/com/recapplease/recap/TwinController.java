package com.recapplease.recap;

import java.security.Principal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** The fan's twin notifications: who said hi, and who they are connected with. */
@RestController
class TwinController {

    private final TwinInbox inbox;

    TwinController(TwinInbox inbox) {
        this.inbox = inbox;
    }

    record Answer(boolean accept) {
    }

    @GetMapping("/api/twins/inbox")
    TwinInbox.Inbox inbox(Principal user) {
        return inbox.of(user.getName());
    }

    @PostMapping("/api/twins/inbox/{id}")
    TwinInbox.Inbox answer(@PathVariable long id, @RequestBody Answer answer, Principal user) {
        return inbox.answer(user.getName(), id, answer.accept());
    }
}
