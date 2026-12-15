package com.doculab.document_service.content;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.List;
import java.util.random.RandomGenerator;

/** Gives new untitled documents a random, memorable name such as "Caffeinated Narwhal 42". */
@Component
public class MemeNameGenerator {

    static final List<String> ADJECTIVES = List.of(
            "Caffeinated", "Sneaky", "Majestic", "Grumpy", "Turbo", "Sleepy", "Chaotic", "Fluffy",
            "Galaxy-Brained", "Unhinged", "Wholesome", "Spicy", "Dramatic", "Suspicious", "Legendary",
            "Confused", "Overengineered", "Crispy", "Smol", "Distinguished");

    static final List<String> NOUNS = List.of(
            "Narwhal", "Pickle", "Capybara", "Potato", "Goose", "Waffle", "Llama", "Doge",
            "Burrito", "Penguin", "Cactus", "Hamster", "Platypus", "Noodle", "Raccoon",
            "Axolotl", "Taco", "Walrus", "Meatball", "Corgi");

    private final RandomGenerator random;

    public MemeNameGenerator() {
        this(new SecureRandom());
    }

    MemeNameGenerator(RandomGenerator random) {
        this.random = random;
    }

    public String next() {
        return ADJECTIVES.get(random.nextInt(ADJECTIVES.size())) + " "
                + NOUNS.get(random.nextInt(NOUNS.size())) + " "
                + (10 + random.nextInt(90));
    }
}
