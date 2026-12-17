package com.mani.shortener.analytics;

public interface ClickEventPublisher {
    void publish(ClickEvent event);
}
