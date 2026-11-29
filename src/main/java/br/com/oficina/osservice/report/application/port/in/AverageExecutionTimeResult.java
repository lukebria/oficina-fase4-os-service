package br.com.oficina.osservice.report.application.port.in;

public record AverageExecutionTimeResult(long finalizedOrders, double averageExecutionMinutes, double averageExecutionHours) {}
