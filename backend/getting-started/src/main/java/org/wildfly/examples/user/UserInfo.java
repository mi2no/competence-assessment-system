package org.wildfly.examples.user;

/**
 * Personal data of a user, provided by the user's source.
 * Not stored in this system's database; extend it as sources provide more.
 */
public record UserInfo(String nick) {}
