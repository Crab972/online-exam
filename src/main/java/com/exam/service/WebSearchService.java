package com.exam.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@Slf4j
public class WebSearchService {

    private final OkHttpClient httpClient = new OkHttpClient();

    /**
     * 简单网页搜索（使用百度搜索）
     */
    public String searchWeb(String query) {
        try {
            // 构建百度搜索URL
            String searchUrl = "https://www.baidu.com/s?wd=" + java.net.URLEncoder.encode(query, "UTF-8");
            
            Request request = new Request.Builder()
                    .url(searchUrl)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/91.0.4472.124 Safari/537.36")
                    .build();

            try (Response response = httpClient.newCall(request).execute()) {
                if (!response.isSuccessful()) {
                    return "搜索失败，HTTP状态码: " + response.code();
                }

                String html = response.body().string();
                Document doc = Jsoup.parse(html);
                
                // 提取搜索结果
                Elements resultElements = doc.select(".result.c-container");
                if (resultElements.isEmpty()) {
                    resultElements = doc.select(".c-container");
                }
                
                StringBuilder result = new StringBuilder();
                result.append("搜索关键词：").append(query).append("\n\n");
                
                int count = 0;
                for (Element element : resultElements) {
                    if (count >= 5) break; // 只取前5个结果
                    
                    String title = element.select("h3 a").text();
                    String url = element.select("h3 a").attr("href");
                    String content = element.select(".content-right_8Zs40").text();
                    if (content.isEmpty()) {
                        content = element.select(".c-abstract").text();
                    }
                    
                    if (!title.isEmpty() && !url.isEmpty()) {
                        result.append("标题：").append(title).append("\n");
                        result.append("链接：").append(url).append("\n");
                        if (!content.isEmpty()) {
                            result.append("摘要：").append(content.substring(0, Math.min(content.length(), 200))).append("...\n");
                        }
                        result.append("---\n");
                        count++;
                    }
                }
                
                if (count == 0) {
                    return "未找到相关搜索结果";
                }
                
                return result.toString();
            }
        } catch (Exception e) {
            log.error("网页搜索失败", e);
            return "搜索失败：" + e.getMessage();
        }
    }

    /**
     * 获取天气信息（使用 wttr.in 全球天气 API，JSON 格式，含风力/湿度/体感温度等）
     */
    public String getWeather(String city) {
        try {
            // 城市名转拼音简写映射
            String cityPinyin = convertCityToPinyin(city);

            // wttr.in API：返回完整 JSON（当前天气 + 3天预报）
            String weatherUrl = "https://wttr.in/" + java.net.URLEncoder.encode(cityPinyin, "UTF-8")
                    + "?format=j1&lang=zh";

            Request request = new Request.Builder()
                    .url(weatherUrl)
                    .header("User-Agent", "Mozilla/5.0")
                    .build();

            try (Response response = httpClient.newCall(request).execute()) {
                if (!response.isSuccessful()) {
                    return "获取天气失败，HTTP状态码: " + response.code();
                }

                String json = response.body().string();
                com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                com.fasterxml.jackson.databind.JsonNode root = mapper.readTree(json);

                StringBuilder sb = new StringBuilder();
                sb.append(city).append("天气信息：\n\n");

                // 当前天气
                com.fasterxml.jackson.databind.JsonNode current = root.path("current_condition").get(0);
                if (!current.isMissingNode()) {
                    sb.append("【当前天气】\n");
                    sb.append("温度：").append(current.path("temp_C").asText()).append("℃");
                    sb.append("（体感 ").append(current.path("FeelsLikeC").asText()).append("℃）\n");
                    sb.append("天气：").append(current.path("lang_zh").get(0).path("value").asText()).append("\n");
                    sb.append("风力：").append(current.path("windspeedKmph").asText()).append(" km/h");
                    sb.append("，风向：").append(current.path("winddir16Point").asText()).append("\n");
                    sb.append("湿度：").append(current.path("humidity").asText()).append("%\n");
                    sb.append("能见度：").append(current.path("visibility").asText()).append(" km\n");
                    sb.append("气压：").append(current.path("pressure").asText()).append(" hPa\n\n");
                }

                // 未来预报
                com.fasterxml.jackson.databind.JsonNode forecasts = root.path("weather");
                sb.append("【未来预报】\n");
                int dayCount = 0;
                for (com.fasterxml.jackson.databind.JsonNode day : forecasts) {
                    if (dayCount >= 3) break;
                    String date = day.path("date").asText();
                    String maxTemp = day.path("maxtempC").asText();
                    String minTemp = day.path("mintempC").asText();
                    String desc = "";
                    com.fasterxml.jackson.databind.JsonNode hourly = day.path("hourly");
                    if (hourly.size() > 0) {
                        com.fasterxml.jackson.databind.JsonNode langZh = hourly.get(0).path("lang_zh");
                        if (langZh.size() > 0) {
                            desc = langZh.get(0).path("value").asText();
                        }
                    }
                    String label = dayCount == 0 ? "今天" : dayCount == 1 ? "明天" : "后天";
                    sb.append(label).append("（").append(date).append("）：");
                    sb.append(minTemp).append("℃ ~ ").append(maxTemp).append("℃，").append(desc).append("\n");
                    dayCount++;
                }

                if (dayCount == 0) {
                    return "无法获取" + city + "的天气信息";
                }

                return sb.toString();
            }
        } catch (Exception e) {
            log.error("获取天气失败", e);
            return "获取天气失败：" + e.getMessage();
        }
    }

    /**
     * 将中文城市名转为 wttr.in 用的拼音/英文名
     */
    private String convertCityToPinyin(String city) {
        // 常见城市映射
        Map<String, String> cityMap = new HashMap<>();
        cityMap.put("北京", "Beijing");
        cityMap.put("上海", "Shanghai");
        cityMap.put("广州", "Guangzhou");
        cityMap.put("深圳", "Shenzhen");
        cityMap.put("杭州", "Hangzhou");
        cityMap.put("成都", "Chengdu");
        cityMap.put("重庆", "Chongqing");
        cityMap.put("武汉", "Wuhan");
        cityMap.put("南京", "Nanjing");
        cityMap.put("西安", "Xian");
        cityMap.put("天津", "Tianjin");
        cityMap.put("苏州", "Suzhou");
        cityMap.put("长沙", "Changsha");
        cityMap.put("郑州", "Zhengzhou");
        cityMap.put("青岛", "Qingdao");
        cityMap.put("大连", "Dalian");
        cityMap.put("厦门", "Xiamen");
        cityMap.put("昆明", "Kunming");
        cityMap.put("福州", "Fuzhou");
        cityMap.put("合肥", "Hefei");
        cityMap.put("济南", "Jinan");
        cityMap.put("沈阳", "Shenyang");
        cityMap.put("哈尔滨", "Harbin");
        cityMap.put("长春", "Changchun");
        cityMap.put("太原", "Taiyuan");
        cityMap.put("贵阳", "Guiyang");
        cityMap.put("南宁", "Nanning");
        cityMap.put("南昌", "Nanchang");
        cityMap.put("石家庄", "Shijiazhuang");
        cityMap.put("呼和浩特", "Hohhot");
        cityMap.put("乌鲁木齐", "Urumqi");
        cityMap.put("拉萨", "Lhasa");
        cityMap.put("银川", "Yinchuan");
        cityMap.put("兰州", "Lanzhou");
        cityMap.put("西宁", "Xining");
        cityMap.put("海口", "Haikou");

        // 精确匹配
        if (cityMap.containsKey(city)) {
            return cityMap.get(city);
        }

        // 模糊匹配（city可能是"北京天气"等形式）
        for (Map.Entry<String, String> entry : cityMap.entrySet()) {
            if (city.contains(entry.getKey())) {
                return entry.getValue();
            }
        }

        // 区/县级地名映射到上级城市拼音
        Map<String, String> districtPinyinMap = buildDistrictPinyinMap();
        if (districtPinyinMap.containsKey(city)) {
            return districtPinyinMap.get(city);
        }
        for (Map.Entry<String, String> entry : districtPinyinMap.entrySet()) {
            if (city.contains(entry.getKey())) {
                return entry.getValue();
            }
        }

        // 兜底：直接尝试用原词（wttr.in 也支持部分中文城市名）
        return city;
    }

    /**
     * 构建区/县级地名 → 上级城市拼音（wttr.in 用）映射
     */
    private Map<String, String> buildDistrictPinyinMap() {
        Map<String, String> map = new HashMap<>();
        // 广州各区
        map.put("花都", "Guangzhou");
        map.put("白云", "Guangzhou");
        map.put("天河", "Guangzhou");
        map.put("番禺", "Guangzhou");
        map.put("黄埔", "Guangzhou");
        map.put("增城", "Guangzhou");
        map.put("从化", "Guangzhou");
        map.put("南沙", "Guangzhou");
        map.put("越秀", "Guangzhou");
        map.put("荔湾", "Guangzhou");
        map.put("海珠", "Guangzhou");
        // 上海各区
        map.put("浦东", "Shanghai");
        map.put("闵行", "Shanghai");
        map.put("徐汇", "Shanghai");
        map.put("静安", "Shanghai");
        map.put("黄浦", "Shanghai");
        map.put("虹口", "Shanghai");
        map.put("杨浦", "Shanghai");
        map.put("长宁", "Shanghai");
        map.put("普陀", "Shanghai");
        map.put("宝山", "Shanghai");
        map.put("松江", "Shanghai");
        map.put("嘉定", "Shanghai");
        map.put("奉贤", "Shanghai");
        map.put("青浦", "Shanghai");
        map.put("崇明", "Shanghai");
        // 北京各区
        map.put("海淀", "Beijing");
        map.put("朝阳", "Beijing");
        map.put("东城", "Beijing");
        map.put("西城", "Beijing");
        map.put("丰台", "Beijing");
        map.put("石景山", "Beijing");
        map.put("通州", "Beijing");
        map.put("大兴", "Beijing");
        map.put("昌平", "Beijing");
        map.put("顺义", "Beijing");
        map.put("房山", "Beijing");
        map.put("怀柔", "Beijing");
        map.put("密云", "Beijing");
        map.put("延庆", "Beijing");
        map.put("门头沟", "Beijing");
        map.put("平谷", "Beijing");
        // 深圳各区
        map.put("龙岗", "Shenzhen");
        map.put("龙华", "Shenzhen");
        map.put("宝安", "Shenzhen");
        map.put("南山", "Shenzhen");
        map.put("福田", "Shenzhen");
        map.put("罗湖", "Shenzhen");
        map.put("光明", "Shenzhen");
        map.put("坪山", "Shenzhen");
        map.put("盐田", "Shenzhen");
        // 成都各区
        map.put("武侯", "Chengdu");
        map.put("锦江", "Chengdu");
        map.put("青羊", "Chengdu");
        map.put("金牛", "Chengdu");
        map.put("成华", "Chengdu");
        map.put("龙泉驿", "Chengdu");
        map.put("双流", "Chengdu");
        map.put("郫都", "Chengdu");
        map.put("新都", "Chengdu");
        // 杭州各区
        map.put("西湖", "Hangzhou");
        map.put("萧山", "Hangzhou");
        map.put("余杭", "Hangzhou");
        map.put("滨江", "Hangzhou");
        map.put("拱墅", "Hangzhou");
        map.put("上城", "Hangzhou");
        return map;
    }

    /**
     * 判断是否需要联网搜索
     */
    public boolean needWebSearch(String question) {
        String lowerQuestion = question.toLowerCase();
        // 天气相关
        if (lowerQuestion.contains("天气") || lowerQuestion.contains("气温") || lowerQuestion.contains("温度") 
                || lowerQuestion.contains("下雨") || lowerQuestion.contains("下雪")) {
            return true;
        }
        // 实时信息
        if (lowerQuestion.contains("今天") || lowerQuestion.contains("现在") || lowerQuestion.contains("实时")
                || lowerQuestion.contains("最新") || lowerQuestion.contains("新闻")) {
            return true;
        }
        // 具体地点
        if (lowerQuestion.contains("北京") || lowerQuestion.contains("上海") || lowerQuestion.contains("广州")
                || lowerQuestion.contains("深圳") || lowerQuestion.contains("杭州") || lowerQuestion.contains("城市")) {
            return true;
        }
        return false;
    }

    /**
     * 智能回答（结合搜索）
     */
    public String smartAnswer(String question) {
        if (question.contains("天气")) {
            String city = extractCityFromQuestion(question);
            if (city == null) {
                return "抱歉，未能识别您查询的城市，请尝试使用城市名（如北京、广州等）查询天气。";
            }
            String weatherResult = getWeather(city);
            // 如果用户提到的是区/县级地名，提示已映射到上级城市
            String districtNote = "";
            for (Map.Entry<String, String> entry : buildDistrictToCityMap().entrySet()) {
                if (question.contains(entry.getKey()) && entry.getValue().equals(city)) {
                    districtNote = "您查询的是「" + entry.getKey() + "」，已为您展示上级城市「" + city + "」的天气数据。\n\n";
                    break;
                }
            }
            return districtNote + weatherResult;
        } else {
            return searchWeb(question);
        }
    }

    /**
     * 从问题中提取城市名（优先精确城市名，其次区/县级映射到上级城市）
     */
    private String extractCityFromQuestion(String question) {
        String[] cities = {"北京", "上海", "广州", "深圳", "杭州", "成都", "重庆", "武汉",
                "南京", "西安", "天津", "苏州", "长沙", "郑州", "青岛", "大连", "厦门",
                "昆明", "福州", "合肥", "济南", "沈阳", "哈尔滨", "长春", "太原", "贵阳",
                "南宁", "南昌", "石家庄", "呼和浩特", "乌鲁木齐", "拉萨", "银川", "兰州",
                "西宁", "海口"};
        // 优先匹配精确城市名
        for (String c : cities) {
            if (question.contains(c)) return c;
        }
        // 匹配不到则尝试区/县级名 → 映射到上级城市
        Map<String, String> districtToCity = buildDistrictToCityMap();
        for (Map.Entry<String, String> entry : districtToCity.entrySet()) {
            if (question.contains(entry.getKey())) return entry.getValue();
        }
        return null; // 无法识别时返回null，由调用方处理
    }

    /**
     * 构建区/县级地名 → 上级城市中文名映射（与 buildDistrictPinyinMap 保持同步）
     */
    private Map<String, String> buildDistrictToCityMap() {
        Map<String, String> map = new HashMap<>();
        // 广州各区
        map.put("花都", "广州"); map.put("白云", "广州"); map.put("天河", "广州");
        map.put("番禺", "广州"); map.put("黄埔", "广州"); map.put("增城", "广州");
        map.put("从化", "广州"); map.put("南沙", "广州"); map.put("越秀", "广州");
        map.put("荔湾", "广州"); map.put("海珠", "广州");
        // 上海各区
        map.put("浦东", "上海"); map.put("闵行", "上海"); map.put("徐汇", "上海");
        map.put("静安", "上海"); map.put("黄浦", "上海"); map.put("虹口", "上海");
        map.put("杨浦", "上海"); map.put("长宁", "上海"); map.put("普陀", "上海");
        map.put("宝山", "上海"); map.put("松江", "上海"); map.put("嘉定", "上海");
        map.put("奉贤", "上海"); map.put("青浦", "上海"); map.put("崇明", "上海");
        // 北京各区
        map.put("海淀", "北京"); map.put("朝阳", "北京"); map.put("东城", "北京");
        map.put("西城", "北京"); map.put("丰台", "北京"); map.put("石景山", "北京");
        map.put("通州", "北京"); map.put("大兴", "北京"); map.put("昌平", "北京");
        map.put("顺义", "北京"); map.put("房山", "北京"); map.put("怀柔", "北京");
        map.put("密云", "北京"); map.put("延庆", "北京"); map.put("门头沟", "北京");
        map.put("平谷", "北京");
        // 深圳各区
        map.put("龙岗", "深圳"); map.put("龙华", "深圳"); map.put("宝安", "深圳");
        map.put("南山", "深圳"); map.put("福田", "深圳"); map.put("罗湖", "深圳");
        map.put("光明", "深圳"); map.put("坪山", "深圳"); map.put("盐田", "深圳");
        // 成都各区
        map.put("武侯", "成都"); map.put("锦江", "成都"); map.put("青羊", "成都");
        map.put("金牛", "成都"); map.put("成华", "成都"); map.put("龙泉驿", "成都");
        map.put("双流", "成都"); map.put("郫都", "成都"); map.put("新都", "成都");
        // 杭州各区
        map.put("萧山", "杭州"); map.put("余杭", "杭州"); map.put("滨江", "杭州");
        map.put("拱墅", "杭州"); map.put("上城", "杭州");
        // 注意："西湖"同时也是风景名胜，为避免误匹配不做映射
        return map;
    }
}