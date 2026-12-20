package com.example.demo.config;

import com.example.demo.Entity.Category;
import com.example.demo.Repository.CategoryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DataSeederTest {

    @Mock
    private CategoryRepository categoryRepository;

    @Test
    void seedsRequiredCategoriesOnlyOnceAcrossRuns() {
        List<String> storedNames = new ArrayList<>();
        when(categoryRepository.existsByName(anyString()))
                .thenAnswer(invocation -> storedNames.contains(invocation.getArgument(0)));
        when(categoryRepository.save(any(Category.class))).thenAnswer(invocation -> {
            Category category = invocation.getArgument(0);
            storedNames.add(category.getName());
            return category;
        });

        DataSeeder seeder = new DataSeeder(categoryRepository);
        seeder.run();
        seeder.run();

        assertEquals(List.of(
                "Slingshots",
                "Slingshot Accessories",
                "Rubber Bands",
                "Steel Balls",
                "Pouches",
                "Other Accessories"), storedNames);
    }
}
