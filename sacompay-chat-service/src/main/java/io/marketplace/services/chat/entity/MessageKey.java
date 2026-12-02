package io.marketplace.services.chat.entity;

import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Message identity is scoped to a chat, just like the client retry key. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MessageKey implements Serializable {
    private String chatId;
    private String messageId;
}
