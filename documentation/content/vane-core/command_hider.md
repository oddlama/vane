```toml
title = "Command Hider"
icon = "minecraft:spider_eye"
module = "vane-core"
```

---
Do you hate it that players can infer the commands and plugins installed on your server? This is possible because they
get a different error message for unknown commands as opposed to just lacking the required permission.

Vane replaces the error message with the exact message your server shows for unknown commands,
which prevents leaking any information. If you turn that message off with `messages.send-command-parse-failure-message`
in `config/paper-global.yml`, or another plugin changes it, vane follows suit. Additionally, tab completion will only
show commands to which a player has access.
