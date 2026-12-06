package com.permguard;

// Runs inside a process started by Shizuku with shell (ADB) privileges.
interface IPrivilegedService {
    // Reserved by Shizuku: called when the service should exit.
    void destroy() = 16777114;

    // Runs a command (no shell interpretation). Returns "<exitCode>\n<output>".
    String run(in String[] args) = 1;

    int uid() = 2;
}
