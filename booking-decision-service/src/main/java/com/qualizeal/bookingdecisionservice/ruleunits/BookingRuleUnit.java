package com.qualizeal.bookingdecisionservice.ruleunits;

import com.qualizeal.bookingdecisionservice.models.BookingDecision;
import org.drools.ruleunits.api.DataSource;
import org.drools.ruleunits.api.DataStore;
import org.drools.ruleunits.api.RuleUnitData;

public class BookingRuleUnit implements RuleUnitData {

    private final DataStore<BookingDecision> bookings = DataSource.createStore();

    public DataStore<BookingDecision> getBookings() {
        return bookings;
    }
}
