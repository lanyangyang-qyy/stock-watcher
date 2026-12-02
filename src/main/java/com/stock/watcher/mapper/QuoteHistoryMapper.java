package com.stock.watcher.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.stock.watcher.model.QuoteHistory;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface QuoteHistoryMapper extends BaseMapper<QuoteHistory> {
}
