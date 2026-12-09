# Online Chat Application

A multi-client chat room over TCP, written in plain Java (no external
libraries). One server accepts any number of console clients; every message
a client sends is broadcast to all other connected clients in real time.

## Features

- **Thread-per-client server** — each connection is handled independently, so
  one slow or dead client never blocks the others.
- **Unique user IDs** — the server assigns IDs (User 1, User 2, …) atomically
  as clients connect.
- **Join/leave notifications** — everyone is told when a user arrives or goes.
- **Asynchronous client** — a background receiver thread prints incoming
  messages while you type, with the input prompt redrawn after each message.
- **Graceful disconnects** — typing `exit`, closing the client, or dropping
  the connection all clean up server-side state; failed writes evict dead
  clients automatically.
- **Configurable endpoint** — host and port can be passed on the command line.

## Architecture

```mermaid
flowchart LR
    subgraph Server["ChatServer (port 1234)"]
        accept["Accept loop<br/>(ServerSocket)"]
        registry["Client registry<br/>ConcurrentHashMap&lt;ID, handler&gt;"]
        h1["ClientHandler thread<br/>User 1"]
        h2["ClientHandler thread<br/>User 2"]
        accept --> h1
        accept --> h2
        h1 --- registry
        h2 --- registry
    end
    c1["ChatClient<br/>keyboard + receiver thread"] <-->|TCP, UTF-8 lines| h1
    c2["ChatClient<br/>keyboard + receiver thread"] <-->|TCP, UTF-8 lines| h2
```

The server keeps connected clients in a `ConcurrentHashMap`, so handler
threads can broadcast, join, and leave concurrently without explicit locking.
User IDs come from an `AtomicInteger`, guaranteeing uniqueness under
simultaneous connections.

## Protocol

A deliberately simple line-based protocol (UTF-8, one message per line):

| Direction | Line | Meaning |
| --- | --- | --- |
| Server → client | `Welcome! You are User N. Type 'exit' to quit.` | Sent once on connect; assigns the ID. |
| Server → others | `User N joined the chat.` / `User N left the chat.` | Presence notifications. |
| Client → server | any text line | Chat message, broadcast as `User N: <text>`. |
| Client → server | `exit` | Leave the chat; server closes the connection. |

The sender never receives their own message back — the client already shows
what was typed.

## Build & run

Requires a JDK (11 or newer). From this folder:

```bash
javac ChatServer.java ChatClient.java

# Terminal 1 — start the server (optional port argument)
java ChatServer          # or: java ChatServer 5000

# Terminals 2, 3, ... — one per chatter (optional host/port)
java ChatClient          # or: java ChatClient 192.168.1.10 5000
```

## Example session

```text
$ java ChatClient
Welcome! You are User 1. Type 'exit' to quit.
You: User 2 joined the chat.
You: hello everyone
You: User 2: hi! good to see you
You: exit
Disconnecting from chat...
```

## Possible extensions

- Named users (`/nick <name>`) and private messages (`/msg <user> <text>`)
- Message history replay for late joiners
- TLS sockets (`SSLSocket`) for encrypted transport
- A GUI or web front end on top of the same protocol
