package com.myspace.games;

interface IShell {
    String run(String command) = 1;
    void destroy() = 16777114;
}
