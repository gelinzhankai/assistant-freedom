package io.github.assistantfreedom;

// Only the two fixed provisioning operations are exposed to the app.
interface ISetup {
    String configure(String shortcut, boolean grant) = 1;
    void destroy() = 16777114;
}
