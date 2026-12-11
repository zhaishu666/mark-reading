package com.mark.reader.cli;

import com.mark.reader.ai.EmbeddingClient;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 测试用向量客户端：不联网，返回固定维度的常量向量。
 *  因为该类为任何文本返回的都是同一个常量,所以仅能作为存在性验证,不能作为正确性验证(如检索质量,区分度)
 * */
    class FakeEmbeddingClient implements EmbeddingClient {

        private static final int DIMENSIONS = 1024;

        @Override
        public float[] embed(String text) {
            float[] vector = new float[DIMENSIONS];
            Arrays.fill(vector, 0.01f);
            return vector;
        }

        @Override
        public List<float[]> embedBatch(List<String> texts) {
            List<float[]> result = new ArrayList<>(texts.size());
            for (String text : texts) {
                result.add(embed(text));
            }
            return result;
        }
    }
