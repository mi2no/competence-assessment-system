package org.wildfly.examples.competence.retrieval;

import org.wildfly.examples.competence.retrieval.Source.Group;
import org.wildfly.examples.competence.retrieval.Source.Split;

import java.util.List;

/**
 * The current method: one vector per competence ({@code CompetenceIndexer.indexText}),
 * queried with the solution description lines and the generated assignment texts.
 */
public final class DescriptionRetriever extends FusionRetriever {

    static final String SOLUTION_OBSERVATION =
            "Given an observation about a student's program, retrieve competencies demonstrated by it";
    static final String ASSIGNMENT_DESCRIPTION =
            "Given a description of an assignment, retrieve competencies required to solve it";
    static final String ASSIGNMENT_OBSERVATION =
            "Given an observation about an assignment, retrieve entries matching the description";
    static final String SKILL_LIST =
            "Given a list of competencies, retrieve competencies that are similar, or are a part of them";
    static final String SKILL =
            "Given a competence, retrieve competencies that are similar, or are a part of it";

    /** Weight-0 sources are searched and shown in reports only, for comparison. */
    public static final List<Source> SOURCES = List.of(
            new Source("solutionDescription", Group.SOLUTION, 0, Split.WHOLE,
                    SOLUTION_OBSERVATION, RetrievalInput::solutionDescription),
            new Source("solutionDescriptionLines", Group.SOLUTION, 1, Split.LINES,
                    SOLUTION_OBSERVATION, RetrievalInput::solutionDescription),
            new Source("assignmentRaw", Group.ASSIGNMENT, 0, Split.WHOLE,
                    ASSIGNMENT_DESCRIPTION, RetrievalInput::assignment),
            new Source("assignmentDescription", Group.ASSIGNMENT, 0, Split.WHOLE,
                    ASSIGNMENT_DESCRIPTION, RetrievalInput::assignmentDescription),
            new Source("assignmentDescriptionSentences", Group.ASSIGNMENT, .4, Split.SENTENCES,
                    ASSIGNMENT_OBSERVATION, RetrievalInput::assignmentDescription),
            new Source("assignmentSkills", Group.ASSIGNMENT, 0, Split.WHOLE,
                    SKILL_LIST, RetrievalInput::assignmentSkills),
            new Source("assignmentSkillLines", Group.ASSIGNMENT, .6, Split.LINES,
                    SKILL, RetrievalInput::assignmentSkills)
    );

    public DescriptionRetriever(CompetenceSearch search, int topK, int perGroup) {
        super("description", search, SOURCES, topK, perGroup);
    }
}
