package com.scaffold.business.network.service;

public record NetworkChanged(Long id, String oldType, Integer oldPort, String newType, Integer newPort) { }
