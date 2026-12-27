package org.wildfly.examples.competence.retrieval;

/**
 * The texts candidate retrieval can use for one solution. Any of them may be null or blank
 * (for example when generating it failed); sources built on it then return no results.
 *
 * @param assignment            the original assignment, in any language
 * @param assignmentDescription the English description from AssignmentDescriber.describe
 * @param assignmentSkills      the skill lines from AssignmentDescriber.listSkills
 * @param solutionDescription   the solution description from ArtifactDescriber, one observation per line
 */
public record RetrievalInput(
        String assignment,
        String assignmentDescription,
        String assignmentSkills,
        String solutionDescription
) {}
