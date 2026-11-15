package com.smartfootball.notification;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class DeliveryProcessorTest {
    @Test void retriesTransientFailuresAndStopsAfterFiveAttempts() {
        var repository=mock(NotificationDeliveryRepository.class); var providers=mock(DeliveryProviders.class);
        var delivery=new NotificationDelivery(); delivery.channel=NotificationChannel.EMAIL; delivery.status=DeliveryStatus.PENDING;
        when(repository.pending(anySet(),any(),any())).thenReturn(List.of(delivery)); when(providers.supported(NotificationChannel.EMAIL)).thenReturn(true);
        doThrow(new IllegalStateException("Provider unavailable")).when(providers).send(delivery);
        var processor=new DeliveryProcessor(repository,providers); Instant before=Instant.now(); processor.process();
        assertThat(delivery.status).isEqualTo(DeliveryStatus.RETRY); assertThat(delivery.attempts).isEqualTo(1); assertThat(delivery.nextAttemptAt).isAfter(before);
        delivery.attempts=4; processor.process(); assertThat(delivery.status).isEqualTo(DeliveryStatus.FAILED); assertThat(delivery.attempts).isEqualTo(5);
        assertThat(delivery.failureReason).doesNotContain("Provider unavailable");
    }
    @Test void unsupportedChannelsAreNeverReportedDelivered() {
        var repository=mock(NotificationDeliveryRepository.class); var providers=mock(DeliveryProviders.class);
        var delivery=new NotificationDelivery(); delivery.channel=NotificationChannel.SMS; delivery.status=DeliveryStatus.PENDING;
        when(repository.pending(anySet(),any(),any())).thenReturn(List.of(delivery));
        new DeliveryProcessor(repository,providers).process(); assertThat(delivery.status).isEqualTo(DeliveryStatus.UNSUPPORTED); verify(providers,never()).send(any());
    }
    @Test void successfulDeliveryRecordsTimestamp() {
        var repository=mock(NotificationDeliveryRepository.class); var providers=mock(DeliveryProviders.class);
        var delivery=new NotificationDelivery(); delivery.channel=NotificationChannel.EMAIL; delivery.status=DeliveryStatus.PENDING;
        when(repository.pending(anySet(),any(),any())).thenReturn(List.of(delivery)); when(providers.supported(NotificationChannel.EMAIL)).thenReturn(true);
        new DeliveryProcessor(repository,providers).process(); assertThat(delivery.status).isEqualTo(DeliveryStatus.DELIVERED); assertThat(delivery.deliveredAt).isNotNull(); verify(repository).flush();
    }
}
