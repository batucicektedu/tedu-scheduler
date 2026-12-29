package com.teduscheduler.repository;

import com.teduscheduler.model.SectionCapacity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SectionCapacityRepository extends JpaRepository<SectionCapacity, Long> {

    List<SectionCapacity> findBySemesterId(int semesterId);
}
