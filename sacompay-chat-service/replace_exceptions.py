#!/usr/bin/env python3
# -*- coding: utf-8 -*-
import re

file_path = r"e:\IT-project\sami\sacompay-chat-service\src\main\java\io\marketplace\services\chat\repository\ChatRepository.java"

with open(file_path, 'r', encoding='utf-8') as f:
    content = f.read()

# Replace ApiException.pending()
content = re.sub(r'throw ApiException\.pending\(\)', r'throw ApiException.pending(messageService)', content)

# Replace ApiException.stale()
content = re.sub(r'throw ApiException\.stale\(\)', r'throw ApiException.stale(messageService)', content)

# Replace DraftActions.validateChanges
content = re.sub(r'DraftActions\.validateChanges', r'new DraftActions(messageService).validateChanges', content)

with open(file_path, 'w', encoding='utf-8', newline='\n') as f:
    f.write(content)

print("Successfully updated ChatRepository.java")
