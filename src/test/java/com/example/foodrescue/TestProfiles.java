package com.example.foodrescue;

import com.example.foodrescue.common.DemoData;

import java.util.UUID;

public final class TestProfiles {

    public static final UUID DONOR_A = DemoData.DONOR;
    public static final UUID DONOR_B = UUID.fromString("00000000-0000-0000-0000-00000000d002");
    public static final UUID FUND_A = DemoData.FUND;
    public static final UUID FUND_B = DemoData.FUND_B;
    public static final UUID VOLUNTEER_A = DemoData.DEMO_VOLUNTEER;
    public static final UUID VOLUNTEER_B = UUID.fromString("00000000-0000-0000-0000-0000000000b2");

    public static final String DONOR_A_ID = "00000000-0000-0000-0000-00000000d001";
    public static final String DONOR_B_ID = "00000000-0000-0000-0000-00000000d002";
    public static final String FUND_A_ID = "00000000-0000-0000-0000-00000000f001";
    public static final String FUND_B_ID = "00000000-0000-0000-0000-00000000f002";
    public static final String VOLUNTEER_A_ID = "00000000-0000-0000-0000-00000000b1";
    public static final String VOLUNTEER_B_ID = "00000000-0000-0000-0000-0000000000b2";

    public static final UUID USER_DONOR_A = UUID.fromString("00000000-0000-0000-0000-0000000000e1");
    public static final UUID USER_DONOR_B = UUID.fromString("00000000-0000-0000-0000-0000000000e5");
    public static final UUID USER_ADMIN = UUID.fromString("00000000-0000-0000-0000-0000000000e4");

    private TestProfiles() {
    }
}
