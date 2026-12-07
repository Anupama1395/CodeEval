package com.codeeval.notification.channel.sender;

import java.net.URI;

/** Transport that posts a JSON body to a URL. */
public interface MessageSender {

    /**
     * Sends the body and returns a short description of the result (e.g. "HTTP 200").
     *
     * @throws DeliveryException when the message could not be delivered
     */
    String send(URI target, String jsonBody);
}
