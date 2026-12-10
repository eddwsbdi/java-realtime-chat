# Java Real-Time Chat

A console chat application written in Java. A multithreaded server accepts many clients at once and delivers messages to everyone instantly. The server and client are in a single file.

## Features
- Multiple users chatting at the same time
- Unique usernames
- Broadcast messages with timestamps
- Private messages with `/msg`
- See who is online with `/list`
- Join and leave notifications
- Graceful handling of disconnects and server shutdown

## Requirements
- Java 17 or newer

## How to Run
Compile once:
```bash
javac ChatApp.java
```

Start the server (default port 5000):
```bash
java ChatApp server
```

Start one or more clients in other terminals:
```bash
java ChatApp client
```

Connect to a server on another machine:
```bash
java ChatApp client 192.168.1.10 5000
```

## Commands
| Command | Description |
|---------|-------------|
| `/list` | Show online users |
| `/msg <name> <text>` | Send a private message |
| `/quit` | Leave the chat |

## Example
```
Enter your name:
alice
Welcome, alice! Commands: /list, /msg <name> <text>, /quit
* bob joined the chat
[14:20:05] bob: hi alice!
hello bob
[14:20:09] alice: hello bob
/msg bob see you later
[14:20:15] (private to bob): see you later
```

## How It Works
```
Client A --\                          /--> Client A
Client B ---+--> ChatServer --> broadcast --> Client B
Client C --/   (one thread per client)  \--> Client C
```

## Concepts Used
- `ServerSocket` and `Socket`
- `ExecutorService` thread pool
- `ConcurrentHashMap` for shared state
- Reader thread and main thread on the client
- Shutdown hooks

## Project Structure
```
java-realtime-chat/
├── ChatApp.java
└── README.md
```

## Possible Improvements
- Chat rooms or channels
- Message history saved to a file
- Per-client send queues so one slow client cannot delay others
- Password login or TLS encryption
- A Swing or JavaFX graphical client

## License
MIT
