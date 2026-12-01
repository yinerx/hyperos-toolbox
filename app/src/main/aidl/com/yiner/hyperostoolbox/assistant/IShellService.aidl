package com.yiner.hyperostoolbox.assistant;

interface IShellService {
    void destroy() = 16777114;
    String exec(String command) = 1;
}
