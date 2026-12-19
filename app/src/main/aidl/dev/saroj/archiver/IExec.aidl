package dev.saroj.archiver;

interface IExec {
    void destroy() = 16777114; // transaction id reserved by Shizuku
    String run(String cmd) = 1; // "<exit code>\n<output>"
}
