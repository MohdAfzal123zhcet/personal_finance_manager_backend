package com.personal.personalfinance.controller;

import com.personal.personalfinance.entity.VersionUpdate;
import com.personal.personalfinance.repository.VersionUpdateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/version")
@RequiredArgsConstructor
public class VersionUpdateController {

    private final VersionUpdateRepository repository;

    @GetMapping
    public ResponseEntity<List<VersionUpdate>> getLatestVersions() {
        return ResponseEntity.ok(
                repository.findTop10ByOrderByReleaseDateDesc()
        );
    }

}