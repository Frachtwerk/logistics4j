/*
 * Copyright (C) 2026 Frachtwerk GmbH, Leopoldstraße 7C, 76133 Karlsruhe.
 *
 * This file is part of logistics4j.
 *
 * logistics4j is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * logistics4j is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with logistics4j. If not, see <http://www.gnu.org/licenses/>.
 */

package de.frachtwerk.dtd4j;

import de.frachtwerk.dtd4j.ContentMatcher.Element;
import de.frachtwerk.dtd4j.ContentMatcher.Items;
import de.frachtwerk.dtd4j.ContentMatcher.Option;
import de.frachtwerk.dtd4j.ContentMatcher.Part;
import de.frachtwerk.dtd4j.ContentMatcher.Unit;
import de.frachtwerk.dtd4j.ContentModel.Children;
import de.frachtwerk.dtd4j.Particle.Choice;
import de.frachtwerk.dtd4j.Particle.Name;
import de.frachtwerk.dtd4j.Particle.Sequence;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * Converts between {@link XmlElement}s and Jackson trees: child elements become properties named by
 * the layout, elements that may occur more than once become lists, and the occurrences of a named
 * group become objects of a list property.
 */
final class Binder {

  private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

  private final XmlLayout layout;
  private final Map<String, Shape> shapes;
  // containers whose required content contains themselves; they are never filled in
  private final Set<String> recursive;

  Binder(XmlLayout layout) {
    this.layout = layout;
    this.shapes = Shape.of(layout);
    this.recursive = recursive(layout);
  }

  // ---- reading -------------------------------------------------------------------------------

  /** The value of an element: an object, a text or null. */
  JsonNode toTree(XmlElement element) {
    if (element.nil()) {
      return NODES.nullNode();
    }
    Optional<ContentModel> content = content(element.name());
    if (content.isPresent() && content.get() instanceof Children children) {
      ObjectNode node = NODES.objectNode();
      if (!element.children().isEmpty()) {
        object(node, element, children);
      }
      return node;
    }
    if (!element.children().isEmpty() && !(content.orElse(null) instanceof ContentModel.Mixed)) {
      // ANY or undeclared: bound by name
      ObjectNode node = NODES.objectNode();
      byName(node, element.children(), Shape.NONE, false);
      return node;
    }
    return NODES.stringNode(element.text() == null ? "" : element.text());
  }

  private void object(ObjectNode node, XmlElement element, Children children) {
    Shape shape = shapes.getOrDefault(element.name(), Shape.NONE);
    List<String> names = element.children().stream().map(XmlElement::name).toList();
    Optional<Part> match = ContentMatcher.match(children.particle(), names);
    if (match.isPresent()) {
      fill(node, match.get(), element, shape, false);
    } else {
      // the content does not match the DTD: keep the data, bound by name
      if (shape.group() != null) {
        byOrder(node, element, shape);
      } else {
        byName(node, element.children(), shape, false);
      }
    }
  }

  private void fill(ObjectNode node, Part part, XmlElement element, Shape shape, boolean inGroup) {
    if (part.particle() == shape.group()) {
      ArrayNode groups = array(node, layout.groups().get(element.name()));
      for (Unit unit : part.occurrences()) {
        fillUnit(groups.addObject(), unit, element, shape, true);
      }
      return;
    }
    for (Unit unit : part.occurrences()) {
      fillUnit(node, unit, element, shape, inGroup);
    }
  }

  private void fillUnit(
      ObjectNode node, Unit unit, XmlElement element, Shape shape, boolean inGroup) {
    switch (unit) {
      case Element child -> put(node, element.children().get(child.index()), shape, inGroup);
      case Items items -> items.parts().forEach(p -> fill(node, p, element, shape, inGroup));
      case Option option -> fill(node, option.part(), element, shape, inGroup);
    }
  }

  /**
   * Splits content that does not match into occurrences of the group like the content model would:
   * a new occurrence starts with an element that comes earlier in the group, or with the same
   * element again unless it may repeat. Unknown elements stay in the current occurrence.
   */
  private void byOrder(ObjectNode node, XmlElement element, Shape shape) {
    List<XmlElement> outside = new ArrayList<>();
    List<List<XmlElement>> occurrences = new ArrayList<>();
    List<XmlElement> current = null;
    int last = -1;
    for (XmlElement child : element.children()) {
      int index = shape.groupOrder().indexOf(child.name());
      if (index < 0 && shape.lists().containsKey(child.name())) {
        outside.add(child);
        continue;
      }
      boolean again = index == last && !shape.isList(child.name(), true);
      if (current == null || (index >= 0 && (index < last || again))) {
        current = new ArrayList<>();
        occurrences.add(current);
      }
      if (index >= 0) {
        last = index;
      }
      current.add(child);
    }
    byName(node, outside, shape, false);
    ArrayNode groups = array(node, layout.groups().get(element.name()));
    for (List<XmlElement> occurrence : occurrences) {
      byName(groups.addObject(), occurrence, shape, true);
    }
  }

  private void byName(ObjectNode node, List<XmlElement> children, Shape shape, boolean inGroup) {
    Map<String, Integer> counts = new HashMap<>();
    children.forEach(child -> counts.merge(child.name(), 1, Integer::sum));
    for (XmlElement child : children) {
      String property = layout.property(child.name());
      JsonNode value = toTree(child);
      if (counts.get(child.name()) > 1
          || shape.isList(child.name(), inGroup)
          || shape.isList(child.name(), !inGroup)) {
        array(node, property).add(value);
      } else {
        node.set(property, value);
      }
    }
  }

  private void put(ObjectNode node, XmlElement child, Shape shape, boolean inGroup) {
    String property = layout.property(child.name());
    JsonNode value = toTree(child);
    if (shape.isList(child.name(), inGroup)) {
      array(node, property).add(value);
    } else {
      node.set(property, value);
    }
  }

  private static ArrayNode array(ObjectNode node, String property) {
    return node.get(property) instanceof ArrayNode existing ? existing : node.putArray(property);
  }

  // ---- writing -------------------------------------------------------------------------------

  /** The root element for a value, which may be null; problems go to {@code problems}. */
  XmlElement toRoot(JsonNode value, List<Problem> problems) {
    String name = layout.root();
    if ((value == null || value.isNull()) && fillsNulls(name)) {
      // the root is always required
      List<XmlElement> out = new ArrayList<>();
      absent(name, true, out, name, problems);
      if (!out.isEmpty()) {
        return out.getFirst();
      }
    }
    return toElement(name, value, name, problems);
  }

  /** The element for a non-null value; problems go to {@code problems}. */
  XmlElement toElement(String name, JsonNode value, String path, List<Problem> problems) {
    XmlElement element = new XmlElement(name);
    Optional<ContentModel> content = content(name);
    if (content.isPresent() && content.get() instanceof Children children) {
      if (!(value instanceof ObjectNode data)) {
        problem(problems, ProblemCode.INVALID_VALUE, path, name + " needs an object: " + value);
        return element;
      }
      Shape shape = shapes.getOrDefault(name, Shape.NONE);
      Set<String> used = new HashSet<>();
      List<XmlElement> out = element.children();
      emit(name, children.particle(), data, out, shape, false, true, used, path, problems);
      unmapped(data, used, path, problems);
      if (layout.order() == XmlLayout.Order.ALPHABETICAL && shape.group() == null) {
        out.sort(Comparator.comparing(XmlElement::name));
      }
      return element;
    }
    if (value.isContainer()) {
      problem(problems, ProblemCode.INVALID_VALUE, path, name + " needs a text: " + value);
      return element;
    }
    return element.text(limit(name, value.asString(), path, problems));
  }

  /**
   * Writes the elements of a particle.
   *
   * @param required whether the content model requires the particle where it stands
   */
  private void emit(
      String element,
      Particle particle,
      ObjectNode data,
      List<XmlElement> out,
      Shape shape,
      boolean inGroup,
      boolean required,
      Set<String> used,
      String path,
      List<Problem> problems) {
    boolean mandatory = required && !particle.occurs().optional();
    if (particle == shape.group()) {
      String property = layout.groups().get(element);
      used.add(property);
      JsonNode groups = data.get(property);
      List<JsonNode> occurrences = new ArrayList<>();
      if (groups instanceof ArrayNode list) {
        list.forEach(occurrences::add);
      }
      if (occurrences.isEmpty() && mandatory && layout.nulls() == XmlLayout.Nulls.REQUIRED) {
        // one occurrence with the required elements, written empty
        occurrences.add(NODES.objectNode());
      }
      for (JsonNode group : occurrences) {
        if (group instanceof ObjectNode groupData) {
          List<XmlElement> block = new ArrayList<>();
          Set<String> groupUsed = new HashSet<>();
          for (Particle part : Shape.parts(particle)) {
            boolean partRequired =
                !(particle instanceof Choice choice) || choice.options().size() == 1;
            emit(
                element,
                part,
                groupData,
                block,
                shape,
                true,
                partRequired,
                groupUsed,
                path,
                problems);
          }
          unmapped(groupData, groupUsed, path, problems);
          if (layout.order() == XmlLayout.Order.ALPHABETICAL) {
            block.sort(Comparator.comparing(XmlElement::name));
          }
          out.addAll(block);
        }
      }
      return;
    }
    switch (particle) {
      case Name name -> {
        String property = layout.property(name.name());
        used.add(property);
        JsonNode value = data.get(property);
        if (fillsNulls(name.name())
            && (value == null
                || value.isNull()
                || (value.isArray() && value.isEmpty() && mandatory))) {
          absent(name.name(), mandatory, out, path + "/" + name.name(), problems);
          return;
        }
        if (value == null) {
          return;
        }
        // a list for an element that may occur once is written as it is; validation reports it
        if (value.isArray()) {
          for (JsonNode item : value) {
            single(name.name(), item, mandatory, out, path, problems);
          }
        } else if (!(shape.isList(name.name(), inGroup) && value.isNull())) {
          single(name.name(), value, mandatory, out, path, problems);
        }
      }
      case Sequence sequence -> {
        for (Particle item : sequence.items()) {
          emit(element, item, data, out, shape, inGroup, mandatory, used, path, problems);
        }
      }
      case Choice choice -> {
        boolean optionRequired = mandatory && choice.options().size() == 1;
        for (Particle option : choice.options()) {
          emit(element, option, data, out, shape, inGroup, optionRequired, used, path, problems);
        }
      }
    }
  }

  private void single(
      String name,
      JsonNode value,
      boolean required,
      List<XmlElement> out,
      String path,
      List<Problem> problems) {
    if (value.isNull()) {
      if (fillsNulls(name)) {
        absent(name, required, out, path + "/" + name, problems);
        return;
      }
      boolean container = content(name).orElse(null) instanceof Children;
      if (container && layout.nullObjects() == XmlLayout.NullObjects.OMIT) {
        return;
      }
      switch (layout.nulls()) {
        case EMPTY -> out.add(new XmlElement(name));
        case NIL -> out.add(new XmlElement(name).nil(true));
        case OMIT, REQUIRED -> {
          // no element; REQUIRED is handled by absent
        }
      }
      return;
    }
    out.add(toElement(name, value, path + "/" + name, problems));
  }

  /** Whether null values of the element are written by {@link #absent}. */
  private boolean fillsNulls(String name) {
    return layout.nulls() == XmlLayout.Nulls.REQUIRED || layout.nullValues().containsKey(name);
  }

  /**
   * Writes the element for a null value or a missing property: its null value if the layout has
   * one, otherwise with {@code nulls: required} an empty element if the element is required; a
   * required container gets its required children, written empty in turn.
   *
   * @param path the path of the element itself
   */
  private void absent(
      String name, boolean required, List<XmlElement> out, String path, List<Problem> problems) {
    String text = layout.nullValues().get(name);
    if (text != null) {
      out.add(new XmlElement(name).text(text));
      return;
    }
    if (!required || layout.nulls() != XmlLayout.Nulls.REQUIRED) {
      return;
    }
    boolean container = content(name).orElse(null) instanceof Children;
    if (container && layout.nullObjects() == XmlLayout.NullObjects.OMIT) {
      return;
    }
    if (container && !recursive.contains(name)) {
      // like an empty object: the required children are written empty in turn
      XmlElement element = toElement(name, NODES.objectNode(), path, problems);
      out.add(element);
      if (!element.children().isEmpty()) {
        return;
      }
    } else {
      out.add(new XmlElement(name));
    }
    if (layout.validation() != XmlLayout.Validation.OFF) {
      problems.add(
          new Problem(
              Severity.WARNING,
              ProblemCode.MISSING_VALUE,
              path,
              "required element " + name + " is written empty because its value is null"));
    }
  }

  /** The text cut to the maximum length of the element, or as it is with an error. */
  private String limit(String name, String text, String path, List<Problem> problems) {
    XmlLayout.MaxLength length = layout.maxLengths().get(name);
    if (length == null) {
      return text;
    }
    int count = text.codePointCount(0, text.length());
    if (count <= length.max()) {
      return text;
    }
    XmlLayout.Overflow overflow = length.overflow() == null ? layout.overflow() : length.overflow();
    if (overflow == XmlLayout.Overflow.TRUNCATE) {
      return text.substring(0, text.offsetByCodePoints(0, length.max()));
    }
    problems.add(
        new Problem(
            Severity.ERROR,
            ProblemCode.VALUE_TOO_LONG,
            path,
            name + " has " + count + " characters, at most " + length.max()));
    return text;
  }

  private void unmapped(ObjectNode data, Set<String> used, String path, List<Problem> problems) {
    for (Map.Entry<String, JsonNode> entry : data.properties()) {
      if (!used.contains(entry.getKey()) && !entry.getValue().isNull()) {
        problem(
            problems,
            ProblemCode.UNMAPPED_PROPERTY,
            path,
            "property " + entry.getKey() + " has no element and is not written");
      }
    }
  }

  private void problem(List<Problem> problems, ProblemCode code, String path, String message) {
    if (layout.validation() != XmlLayout.Validation.OFF) {
      Severity severity =
          layout.validation() == XmlLayout.Validation.ERROR ? Severity.ERROR : Severity.WARNING;
      problems.add(new Problem(severity, code, path, message));
    }
  }

  /**
   * The containers that {@code nulls: required} cannot fill in with their required children,
   * because these lead back to the container, e.g. {@code <!ELEMENT A (B)> <!ELEMENT B (A)>}.
   */
  private static Set<String> recursive(XmlLayout layout) {
    if (layout.nulls() != XmlLayout.Nulls.REQUIRED
        || layout.nullObjects() == XmlLayout.NullObjects.OMIT) {
      return Set.of();
    }
    Map<String, Set<String>> requires = new HashMap<>();
    for (ElementDeclaration declaration : layout.dtd().elements().values()) {
      if (declaration.content() instanceof Children children) {
        Set<String> names = new HashSet<>();
        requiredContainers(layout, children.particle(), true, names);
        requires.put(declaration.name(), names);
      }
    }
    Set<String> recursive = new HashSet<>();
    for (String element : requires.keySet()) {
      if (reaches(element, element, requires, new HashSet<>())) {
        recursive.add(element);
      }
    }
    return Set.copyOf(recursive);
  }

  private static void requiredContainers(
      XmlLayout layout, Particle particle, boolean required, Set<String> into) {
    boolean mandatory = required && !particle.occurs().optional();
    switch (particle) {
      case Name name -> {
        if (mandatory
            && layout.dtd().element(name.name()).map(ElementDeclaration::content).orElse(null)
                instanceof Children) {
          into.add(name.name());
        }
      }
      case Sequence sequence ->
          sequence.items().forEach(item -> requiredContainers(layout, item, mandatory, into));
      case Choice choice -> {
        boolean optionRequired = mandatory && choice.options().size() == 1;
        choice
            .options()
            .forEach(option -> requiredContainers(layout, option, optionRequired, into));
      }
    }
  }

  private static boolean reaches(
      String from, String target, Map<String, Set<String>> requires, Set<String> seen) {
    for (String next : requires.getOrDefault(from, Set.of())) {
      if (next.equals(target) || (seen.add(next) && reaches(next, target, requires, seen))) {
        return true;
      }
    }
    return false;
  }

  private Optional<ContentModel> content(String name) {
    return layout.dtd().element(name).map(ElementDeclaration::content);
  }
}
