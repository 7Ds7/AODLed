package com.binaryunit.aodled.shizuku;

interface IGrantService {
    // The code Shizuku's server calls to stop a user service
    void destroy() = 16777114;

    // Runs pm grant for that user; null on success, else what pm printed
    String grant(String packageName, String permission, int userId) = 1;
}
