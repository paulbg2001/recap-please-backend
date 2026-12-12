package com.recapplease.admin;

import com.recapplease.recap.RecapSimulator;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/simulate")
class SimulationController {

    private final RecapSimulator simulator;

    SimulationController(RecapSimulator simulator) {
        this.simulator = simulator;
    }

    record Created(int created) {
    }

    record Deleted(int deleted) {
    }

    @PostMapping
    Created simulate(@RequestParam(defaultValue = "300") int fans, @RequestParam(defaultValue = "42") long seed) {
        return new Created(simulator.simulate(fans, seed));
    }

    @DeleteMapping
    Deleted delete() {
        return new Deleted(simulator.deleteSimulated());
    }
}
