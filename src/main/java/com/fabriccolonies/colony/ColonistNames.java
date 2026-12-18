package com.fabriccolonies.colony;

import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 132 unique Basic-Latin international citizen names so every citizen in a colony gets a distinct name.
 */
public final class ColonistNames {
    private ColonistNames() {}

    public static final String[] NAMES = {
            "Ahmet", "Zeynep", "Kerem", "Elif", "Emir", "Defne", "Mert", "Selin",
            "Deniz", "Arda", "Ece", "Kaan", "Aylin", "Ozan", "Yusuf", "Lina",
            "Alaric", "Elena", "Rowan", "Clara", "Tarik", "Mira", "Bora", "Nehir",
            "Can", "Duru", "Efe", "Irem", "Berk", "Sude", "Umut", "Melis",
            "Sinan", "Ceren", "Burak", "Asli", "Hakan", "Ebru", "Onur", "Derya",
            "Tolga", "Gizem", "Murat", "Pelin", "Serkan", "Nisan", "Doruk", "Damla",
            "Leo", "Sofia", "Lukas", "Maya", "Hugo", "Aria", "Felix", "Nora",
            "Matteo", "Chloe", "Soren", "Freya", "Liam", "Hana", "Kenji", "Yuna",
            "Omar", "Layla", "Mateo", "Lucia", "Viktor", "Astrid", "Owen", "Iris",
            "Arthur", "Emma", "Oliver", "Olivia", "Noah", "Ava", "Ethan", "Mia",
            "Lucas", "Amelia", "Henry", "Harper", "Julian", "Evelyn", "Theo", "Luna",
            "Gabriel", "Camila", "Daniel", "Stella", "Samuel", "Hazel", "David", "Violet",
            "Marcus", "Aurora", "Adrian", "Savannah", "Roman", "Audrey", "Caleb", "Claire",
            "Nathan", "Bella", "Isaac", "Skylar", "Nolan", "Lucy", "Miles", "Paisley",
            "Ezra", "Naomi", "Silas", "Alice", "Jasper", "Ruby", "Finn", "Eva",
            "Dante", "Sienna", "Marco", "Giulia", "Rafael", "Isabella", "Bruno", "Bianca",
            "Aksel", "Ingrid", "Sami", "Leila"
    };

    public static String pickUniqueName(Set<String> usedNames, RandomSource random) {
        List<String> available = new ArrayList<>();
        for (String candidate : NAMES) {
            if (usedNames == null || !usedNames.contains(candidate)) {
                available.add(candidate);
            }
        }
        if (!available.isEmpty()) {
            return available.get(random.nextInt(available.size()));
        }
        String base = NAMES[random.nextInt(NAMES.length)];
        for (int n = 2; n <= 99; n++) {
            String numbered = base + " " + n;
            if (usedNames == null || !usedNames.contains(numbered)) {
                return numbered;
            }
        }
        return base + " X";
    }
}
