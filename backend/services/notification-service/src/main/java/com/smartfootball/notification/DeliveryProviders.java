package com.smartfootball.notification;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Provider-specific gateways implement this small HTTPS contract; no user-supplied URLs are accepted. */
@Component
class DeliveryProviders {
    private final ObjectProvider<JavaMailSender> mail;
    private final String from;
    private final Map<NotificationChannel,Webhook> webhooks=new EnumMap<>(NotificationChannel.class);
    private final RestClient http;
    DeliveryProviders(ObjectProvider<JavaMailSender> mail,Environment environment,@Value("${sfa.notifications.mail.from:no-reply@smartfootball.local}") String from) {
        this.mail=mail; this.from=from;
        var factory=new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build());
        factory.setReadTimeout(Duration.ofSeconds(10)); this.http=RestClient.builder().requestFactory(factory).build();
        for(NotificationChannel channel:List.of(NotificationChannel.PUSH,NotificationChannel.SMS,NotificationChannel.WHATSAPP)) {
            String prefix="sfa.notifications.providers."+channel.name().toLowerCase(Locale.ROOT);
            String endpoint=environment.getProperty(prefix+".url");
            if(endpoint!=null && !endpoint.isBlank()) {
                URI uri=URI.create(endpoint);
                if(!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost()==null || uri.getUserInfo()!=null) throw new IllegalArgumentException(prefix+".url must be an HTTPS URL without user info");
                webhooks.put(channel,new Webhook(uri,environment.getProperty(prefix+".token","")));
            }
        }
    }
    boolean supported(NotificationChannel channel) { return channel==NotificationChannel.EMAIL ? mail.getIfAvailable()!=null : webhooks.containsKey(channel); }
    void send(NotificationDelivery d) {
        if(d.channel==NotificationChannel.EMAIL) {
            JavaMailSender sender=mail.getIfAvailable(); if(sender==null) throw new IllegalStateException("SMTP is not configured");
            SimpleMailMessage message=new SimpleMailMessage(); message.setFrom(from); message.setTo(d.destination); message.setSubject(d.announcement.title); message.setText(d.announcement.body); sender.send(message);
        } else {
            Webhook webhook=webhooks.get(d.channel); if(webhook==null) throw new IllegalStateException("Provider is not configured");
            var request=http.post().uri(webhook.endpoint()).header("Idempotency-Key",d.getId().toString()).contentType(org.springframework.http.MediaType.APPLICATION_JSON);
            if(!webhook.token().isBlank()) request.header("Authorization","Bearer "+webhook.token());
            request.body(Map.of("deliveryId",d.getId(),"channel",d.channel.name(),"destination",d.destination,"title",d.announcement.title,"body",d.announcement.body)).retrieve().toBodilessEntity();
        }
    }
    private record Webhook(URI endpoint,String token) {}
}
