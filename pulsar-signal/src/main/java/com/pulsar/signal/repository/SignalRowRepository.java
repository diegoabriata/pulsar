package com.pulsar.signal.repository;

import com.pulsar.signal.model.SignalRow;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface SignalRowRepository extends JpaRepository<SignalRow, String> {
    List<SignalRow> findTop200ByOrderByGeneratedAtDesc();
}
