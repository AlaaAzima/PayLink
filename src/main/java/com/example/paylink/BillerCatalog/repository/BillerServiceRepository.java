package com.example.paylink.BillerCatalog.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import com.example.paylink.BillerCatalog.model.BillerService;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface BillerServiceRepository  extends JpaRepository<BillerService, String>{

    // get all services for a biller
    List<BillerService> findByBiller_BillerId(String billerId);
    List<BillerService> findByBiller_BillerIdAndEnabledTrue(String billerId);
    java.util.Optional<BillerService> findByServiceIdAndBiller_BillerId(String serviceId, String billerId);

}
