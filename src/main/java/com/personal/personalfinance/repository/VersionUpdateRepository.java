package com.personal.personalfinance.repository;

import com.personal.personalfinance.entity.VersionUpdate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VersionUpdateRepository extends JpaRepository<VersionUpdate, Long> {

    List<VersionUpdate> findTop10ByOrderByReleaseDateDesc();

}
