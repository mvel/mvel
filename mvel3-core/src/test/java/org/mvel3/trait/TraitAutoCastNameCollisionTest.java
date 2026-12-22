package org.mvel3.trait;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TraitAutoCastNameCollisionTest {

    static class Billing {
        public interface Event {
            String getInvoiceNumber();
        }

        public interface Invoice {
            Event getEvent();
        }
    }

    static class Calendar {
        public interface Event {
            String getVenue();
        }

        public interface Meeting {
            Event getEvent();
        }

        public interface Agenda {
            java.util.List<Event> getEvents();
        }
    }

    @Test
    void sameSimpleNameInterfacesInDifferentScopesAreProxiedIndependently() {
        Object billing = TraitProxy.autoCast(Billing.Event.class, Map.of("invoiceNumber", "INV-42"));
        Object calendar = TraitProxy.autoCast(Calendar.Event.class, Map.of("venue", "Room 7"));

        assertThat(billing).isInstanceOf(Billing.Event.class);
        assertThat(calendar).isInstanceOf(Calendar.Event.class);
        assertThat(((Billing.Event) billing).getInvoiceNumber()).isEqualTo("INV-42");
        assertThat(((Calendar.Event) calendar).getVenue()).isEqualTo("Room 7");
    }

    @Test
    void nestedSameSimpleNameInterfacesResolveToTheirOwnDeclaration() {
        Object invoice = TraitProxy.autoCast(Billing.Invoice.class,
            Map.of("event", Map.of("invoiceNumber", "INV-7")));
        Object meeting = TraitProxy.autoCast(Calendar.Meeting.class,
            Map.of("event", Map.of("venue", "Boardroom")));

        assertThat(((Billing.Invoice) invoice).getEvent().getInvoiceNumber()).isEqualTo("INV-7");
        assertThat(((Calendar.Meeting) meeting).getEvent().getVenue()).isEqualTo("Boardroom");
    }

    @Test
    void sameSimpleNameElementTypesInListsResolveToTheirOwnDeclaration() {
        Object agenda = TraitProxy.autoCast(Calendar.Agenda.class,
            Map.of("events", java.util.List.of(Map.of("venue", "Hall A"))));

        assertThat(((Calendar.Agenda) agenda).getEvents().get(0).getVenue()).isEqualTo("Hall A");
    }
}
