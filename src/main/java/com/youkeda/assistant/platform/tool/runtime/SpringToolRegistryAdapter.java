package com.youkeda.assistant.platform.tool.runtime;

import com.youkeda.assistant.platform.tool.ToolDescriptor;
import com.youkeda.assistant.platform.tool.ToolRegistry;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** 将现有 ToolCatalog 适配为平台 ToolRegistry。 */
@Component
public final class SpringToolRegistryAdapter implements ToolRegistry {

    private final ToolCatalog catalog;
    private final ToolAvailabilityPolicy availabilityPolicy;
    private final ToolMetadataCatalog metadataCatalog;

    public SpringToolRegistryAdapter(
            ToolCatalog catalog,
            ToolAvailabilityPolicy availabilityPolicy,
            ToolMetadataCatalog metadataCatalog) {
        this.catalog = catalog;
        this.availabilityPolicy = availabilityPolicy;
        this.metadataCatalog = metadataCatalog;
    }

    @Override
    public Collection<ToolDescriptor> all() {
        ensureUniqueNames();
        return catalog.bindings().values().stream()
                .map(this::descriptor)
                .sorted(Comparator.comparing(ToolDescriptor::name))
                .toList();
    }

    @Override
    public Optional<ToolDescriptor> find(String name) {
        ensureUniqueNames();
        ToolCatalog.ToolBinding binding = catalog.bindings().get(name);
        return binding == null ? Optional.empty() : Optional.of(descriptor(binding));
    }

    private ToolDescriptor descriptor(ToolCatalog.ToolBinding binding) {
        String name = binding.specification().name();
        return new ToolDescriptor(
                name,
                binding.specification().description(),
                metadataCatalog.category(name),
                metadataCatalog.ownerFeature(name),
                metadataCatalog.sensitive(name),
                availabilityPolicy.isEnabled(name));
    }

    private void ensureUniqueNames() {
        if (!catalog.duplicateNames().isEmpty()) {
            throw new IllegalStateException(
                    "Duplicate Tool names: " + catalog.duplicateNames());
        }
    }
}
