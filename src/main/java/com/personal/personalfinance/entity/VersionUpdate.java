package com.personal.personalfinance.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "version_updates")
public class VersionUpdate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String version;

    private LocalDate releaseDate;

    @Column(columnDefinition = "TEXT")
    private String changes; // JSON string

}
