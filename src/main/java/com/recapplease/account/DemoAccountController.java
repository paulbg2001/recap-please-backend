package com.recapplease.account;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/demo/accounts")
class DemoAccountController {

    @GetMapping
    List<DemoAccount> accounts() {
        return DemoAccounts.ALL;
    }
}
