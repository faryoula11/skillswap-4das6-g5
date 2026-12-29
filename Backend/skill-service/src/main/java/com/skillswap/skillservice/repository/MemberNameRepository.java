package com.skillswap.skillservice.repository;

import com.skillswap.skillservice.model.MemberName;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberNameRepository extends JpaRepository<MemberName, String> {
}
