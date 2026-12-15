package io.ltr8.number;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.module.ModuleDescriptor;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** The module a caller is given: the one package, and no dependency handed on. */
class ModuleTest {

    @Test
    void theModuleExportsTheOnePackageAndRequiresTheBaseAndUnicodeUnitsAlone() throws Exception {
        Path root = Path.of(NumberGrammar.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        ModuleDescriptor module;
        try (InputStream in = Files.newInputStream(root.resolve("module-info.class"))) {
            module = ModuleDescriptor.read(in);
        }
        assertEquals("io.ltr8.number", module.name());
        assertEquals(Set.of("io.ltr8.number"),
                module.exports().stream().map(ModuleDescriptor.Exports::source).collect(Collectors.toSet()));
        assertEquals(Set.of("java.base", "io.ltr8.unicode.units"),
                module.requires().stream().map(ModuleDescriptor.Requires::name).collect(Collectors.toSet()));
        // No type of ltr8-unicode-units is in this surface, so a caller is not handed the module.
        assertTrue(module.requires().stream().noneMatch(r -> r.modifiers().contains(ModuleDescriptor.Requires.Modifier
                .TRANSITIVE)));
    }
}
