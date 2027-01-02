package com.smartfootball.notification;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.env.MockEnvironment;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class DeliveryProvidersTest {
    @Test void rejectsWebhookEndpointsThatAreNotHttpsOrCarryUserInfo() {
        MockEnvironment environment = new MockEnvironment();
        ObjectProvider<JavaMailSender> mail = mock(ObjectProvider.class);
        for (String url : new String[] {
                "http://push.example.org/hook",
                "https://user:secret@push.example.org/hook",
                "ftp://push.example.org/hook"
        }) {
            environment.setProperty("sfa.notifications.providers.push.url", url);
            assertThatThrownBy(() -> new DeliveryProviders(mail, environment, "no-reply@example.org"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("sfa.notifications.providers.push.url must be an HTTPS URL without user info");
        }
    }

    @Test void smtpDeliveryUsesConfiguredSenderAndPopulatesMessage() {
        JavaMailSender sender = mock(JavaMailSender.class);
        ObjectProvider<JavaMailSender> mail = mock(ObjectProvider.class);
        when(mail.getIfAvailable()).thenReturn(sender);
        DeliveryProviders providers = new DeliveryProviders(mail, new MockEnvironment(), "no-reply@academy.test");
        assertThat(providers.supported(NotificationChannel.EMAIL)).isTrue();
        assertThat(providers.supported(NotificationChannel.PUSH)).isFalse();
        var announcement = new Announcement();
        announcement.title = "Convocation";
        announcement.body = "Match samedi";
        var delivery = new NotificationDelivery();
        delivery.channel = NotificationChannel.EMAIL;
        delivery.destination = "parent@example.org";
        delivery.announcement = announcement;
        providers.send(delivery);
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(captor.capture());
        assertThat(captor.getValue().getFrom()).isEqualTo("no-reply@academy.test");
        assertThat(captor.getValue().getTo()).containsExactly("parent@example.org");
        assertThat(captor.getValue().getSubject()).isEqualTo("Convocation");
        assertThat(captor.getValue().getText()).isEqualTo("Match samedi");
    }

    @Test void missingProviderFailsLoudlyInsteadOfSilentlyDroppingDelivery() {
        ObjectProvider<JavaMailSender> mail = mock(ObjectProvider.class);
        DeliveryProviders providers = new DeliveryProviders(mail, new MockEnvironment(), "no-reply@academy.test");
        assertThat(providers.supported(NotificationChannel.EMAIL)).isFalse();
        var delivery = new NotificationDelivery();
        delivery.channel = NotificationChannel.EMAIL;
        assertThatThrownBy(() -> providers.send(delivery)).isInstanceOf(IllegalStateException.class)
                .hasMessage("SMTP is not configured");
        delivery.channel = NotificationChannel.SMS;
        assertThatThrownBy(() -> providers.send(delivery)).isInstanceOf(IllegalStateException.class)
                .hasMessage("Provider is not configured");
    }
}
