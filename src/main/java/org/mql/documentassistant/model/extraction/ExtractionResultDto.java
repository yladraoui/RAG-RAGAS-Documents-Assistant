package org.mql.documentassistant.model.extraction;

import java.util.ArrayList;
import java.util.List;

/**
 * Aggregated result of a structured extraction operation.
 */
public record ExtractionResultDto(
        ExtractionCategory category,
        List<ConceptDto> concepts,
        List<TechnologyDto> technologies,
        List<DateDto> dates,
        List<ConclusionDto> conclusions,
        String rawJson,
        boolean parsedSuccessfully,
        String parseError
) {

    /**
     * Creates a builder for constructing ExtractionResultDto instances.
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for ExtractionResultDto.
     */
    public static class Builder {
        private ExtractionCategory category;
        private List<ConceptDto> concepts = new ArrayList<>();
        private List<TechnologyDto> technologies = new ArrayList<>();
        private List<DateDto> dates = new ArrayList<>();
        private List<ConclusionDto> conclusions = new ArrayList<>();
        private String rawJson = "";
        private boolean parsedSuccessfully = false;
        private String parseError = null;

        public Builder category(ExtractionCategory category) {
            this.category = category;
            return this;
        }

        public Builder concepts(List<ConceptDto> concepts) {
            this.concepts = concepts != null ? concepts : new ArrayList<>();
            return this;
        }

        public Builder technologies(List<TechnologyDto> technologies) {
            this.technologies = technologies != null ? technologies : new ArrayList<>();
            return this;
        }

        public Builder dates(List<DateDto> dates) {
            this.dates = dates != null ? dates : new ArrayList<>();
            return this;
        }

        public Builder conclusions(List<ConclusionDto> conclusions) {
            this.conclusions = conclusions != null ? conclusions : new ArrayList<>();
            return this;
        }

        public Builder rawJson(String rawJson) {
            this.rawJson = rawJson != null ? rawJson : "";
            return this;
        }

        public Builder parsedSuccessfully(boolean parsedSuccessfully) {
            this.parsedSuccessfully = parsedSuccessfully;
            return this;
        }

        public Builder parseError(String parseError) {
            this.parseError = parseError;
            return this;
        }

        public ExtractionResultDto build() {
            return new ExtractionResultDto(
                    category,
                    concepts,
                    technologies,
                    dates,
                    conclusions,
                    rawJson,
                    parsedSuccessfully,
                    parseError
            );
        }
    }
}
