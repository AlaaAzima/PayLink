package com.example.paylink.BillerCatalog.repository;
import com.example.paylink.BillerCatalog.model.BillerService;
import org.springframework.data.jpa.repository.JpaRepository;
import com.example.paylink.BillerCatalog.model.Biller;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface BillerRepository extends JpaRepository<Biller, String> {
    List<Biller> findAll();
    // get active billers
    List<Biller> findByEnabledTrue();
}
