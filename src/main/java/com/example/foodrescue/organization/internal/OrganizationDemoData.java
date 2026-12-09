package com.example.foodrescue.organization.internal;

import com.example.foodrescue.common.DemoData;
import com.example.foodrescue.organization.OrganizationType;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class OrganizationDemoData implements ApplicationRunner {

    private final OrganizationRepository organizationRepository;

    public OrganizationDemoData(OrganizationRepository organizationRepository) {
        this.organizationRepository = organizationRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        seed(DemoData.DONOR, "Демо-донор «Хлібна пекарня»", OrganizationType.DONOR, "10000001", "+380440000001",
                new Address("Київ", "вул. Хлібна", "2", 50.4501, 30.5234));
        seed(DemoData.FUND, "Благодійний фонд «Теплий дім»", OrganizationType.FUND, "20000001", "+380440000002",
                new Address("Київ", "вул. Фондова", "5", 50.4547, 30.5238));
        seed(DemoData.FUND_B, "Благодійний фонд «Спільна допомога»", OrganizationType.FUND, "20000002", "+380440000003",
                new Address("Київ", "просп. Добра", "7", 50.4300, 30.5400));
    }

    private void seed(UUID id, String name, OrganizationType type, String taxId, String phone, Address address) {
        if (organizationRepository.existsById(id)) {
            return;
        }
        Organization organization = new Organization(id, name, type, taxId, phone, address);
        organization.setVerified(true);
        organizationRepository.save(organization);
    }
}
