package com.example.foodrescue.volunteer.internal;

import com.example.foodrescue.common.DemoData;
import com.example.foodrescue.volunteer.TransportType;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(2)
public class VolunteerDemoData implements CommandLineRunner {

    private final VolunteerRepository volunteerRepository;

    public VolunteerDemoData(VolunteerRepository volunteerRepository) {
        this.volunteerRepository = volunteerRepository;
    }

    @Override
    public void run(String... args) {
        if (volunteerRepository.existsById(DemoData.DEMO_VOLUNTEER)) {
            return;
        }
        VolunteerProfile demo = new VolunteerProfile(DemoData.DEMO_VOLUNTEER);
        demo.setFullName("Демо Волонтер");
        demo.setEmail("demo@volunteer.ua");
        demo.setPhone("+380501234567");
        demo.setTransportType(TransportType.CAR);
        demo.setActivityZone("Київ, центр");
        demo.setSearchArea(50.4501, 30.5234, 15.0);
        volunteerRepository.save(demo);
    }
}
