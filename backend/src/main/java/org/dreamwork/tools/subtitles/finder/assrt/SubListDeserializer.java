package org.dreamwork.tools.subtitles.finder.assrt;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.ObjectCodec;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * 兼容 ASSRT 接口中 {@code sub.subs} 的多种返回形态：
 * <ul>
 *     <li>正常的字幕数组：{@code [{...}, {...}]}</li>
 *     <li>空结果对象：{@code {}}</li>
 *     <li>单个字幕对象：{@code {...}}</li>
 *     <li>以字幕 ID 为 key 的对象：{@code {"123": {...}}}</li>
 *     <li>包装对象：{@code {"subs": [...]}}</li>
 * </ul>
 */
public class SubListDeserializer extends JsonDeserializer<List<Sub>> {
    @Override
    public List<Sub> deserialize (JsonParser parser, DeserializationContext context) throws IOException {
        JsonNode node = parser.getCodec ().readTree (parser);
        List<Sub> result = new ArrayList<> ();
        append (node, parser.getCodec (), result);
        return result;
    }

    private static void append (JsonNode node, ObjectCodec codec, List<Sub> result) throws IOException {
        if (node == null || node.isNull () || node.isMissingNode ()) {
            return;
        }
        if (node.isArray ()) {
            for (JsonNode item : node) {
                appendItem (item, codec, result);
            }
            return;
        }
        if (!node.isObject ()) {
            return;
        }
        if (isSubNode (node)) {
            result.add (codec.treeToValue (node, Sub.class));
            return;
        }
        JsonNode nested = node.get ("subs");
        if (nested != null) {
            append (nested, codec, result);
            return;
        }
        Iterator<Map.Entry<String, JsonNode>> fields = node.fields ();
        while (fields.hasNext ()) {
            Map.Entry<String, JsonNode> field = fields.next ();
            JsonNode value = field.getValue ();
            if (value != null && value.isObject ()) {
                appendItem (value, codec, result);
            }
        }
    }

    private static void appendItem (JsonNode item, ObjectCodec codec, List<Sub> result) throws IOException {
        if (item != null && item.isObject ()) {
            result.add (codec.treeToValue (item, Sub.class));
        }
    }

    private static boolean isSubNode (JsonNode node) {
        JsonNode id = node.get ("id");
        return id != null && !id.isNull () && !id.isContainerNode ();
    }
}
