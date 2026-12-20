package com.example.demo.dto;

import java.time.LocalDate;

public record QuickRange(String label, LocalDate from, LocalDate to) {
}