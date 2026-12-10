package com.example.foodrescue.delivery;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DeliveryRequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @ParameterizedTest
    @CsvSource({"0.09,false", "0.10,true", "1.001,false", "99999999.99,true", "100000000.00,false"})
    void pickupWeightMatchesDatabasePrecision(String weight, boolean valid) {
        assertEquals(valid, validator.validate(new PickupRequest(new BigDecimal(weight))).isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"-0.01,false", "0.00,true", "1.001,false", "99999999.99,true", "100000000.00,false"})
    void confirmationWeightMatchesDatabasePrecision(String weight, boolean valid) {
        assertEquals(valid, validator.validate(new ConfirmationRequest("123456", new BigDecimal(weight))).isEmpty());
    }
}
