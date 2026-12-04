package org.hashtagcms.core.repo.helper;

import org.hashtagcms.core.dto.PageLink;
import org.hashtagcms.core.dto.Paginator;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;


public class PaginationUtil {

    public static Paginator addPagination(final List<Map<String, Object>> data, final Long currentPage, final Long count,
                                          final Long limit, final String path, final String prevSign, final String nextSign) {
        Paginator.PaginatorBuilder paginator = Paginator.builder();

        if (count.equals(0L)) {
            return paginator
                    .links(new ArrayList<>())
                    .data(new ArrayList<>())
                    .from(0)
                    .perPage(0)
                    .to(0)
                    .total(0)
                    .currentPage(0)
                    .build();
        }

        paginator.currentPage(currentPage);
        paginator.data(data);
        String joiner = path.contains("?") ? "&" : "?";
        paginator.firstPageUrl(path + joiner + "page=1");

        long from = getOffset(limit, currentPage) + 1L;
        paginator.from(from);

        long lastPage = count%limit == 0 ? count/limit : count/limit + 1;
        paginator.lastPage(lastPage);

        paginator.lastPageUrl(path + joiner + "page=" + lastPage);



        String prevPageUrl = (currentPage <= 1) ? null : path + joiner + "page=" + (currentPage - 1);
        String nextPageUrl = (currentPage == lastPage) ? null : path + joiner + "page=" + (currentPage + 1);

        List<PageLink> pageLinks = createPageLinks(lastPage, currentPage, path, joiner, prevPageUrl, nextPageUrl, prevSign, nextSign);

        paginator.links(pageLinks);
        paginator.nextPageUrl(nextPageUrl);
        paginator.path(path);
        paginator.prevPageUrl(prevPageUrl);
        paginator.perPage(limit);

        long to = Math.min(from + limit, count);
        paginator.to(to);
        paginator.total(count);
        return paginator.build();
    }

    public static Long getOffset(final Long limit, final Long page) {
        return limit * (page - 1);
    }

    // TODO: correct logic
    private static List<PageLink> createPageLinks(final long lastPage, final Long currentPage, final String path,
                                                  final String joiner, final String prevPageUrl, final String nextPageUrl,
                                                  final String prevSign, final String nextSign) {
        List<PageLink> pageLinks = new ArrayList<>();

        // Previous
        if (currentPage > 1) {
            pageLinks.add(PageLink.builder()
                    .url(prevPageUrl)
                    .label(prevSign + " Previous")
                    .build());
        }

        int window = 3;

        // First 2 pages
        for (long i = 1; i <= Math.min(2, lastPage); i++) {
            PageLink.PageLinkBuilder b = PageLink.builder()
                    .url(path + joiner + "page=" + i)
                    .label(String.valueOf(i));
            if (currentPage.equals(i)) {
                b.active(true);
            }
            pageLinks.add(b.build());
        }

        // Ellipsis before centre block
        if (currentPage - window > 3) {
            pageLinks.add(PageLink.builder().label("...").active(true).build());
        }

        // Centre block
        long start = Math.max(3, currentPage - window);
        long end = Math.min(lastPage - 2, currentPage + window);
        for (long i = start; i <= end; i++) {
            PageLink.PageLinkBuilder b = PageLink.builder()
                    .url(path + joiner + "page=" + i)
                    .label(String.valueOf(i));
            if (currentPage.equals(i)) {
                b.active(true);
            }
            pageLinks.add(b.build());
        }

        // Ellipsis after centre block
        if (currentPage + window < lastPage - 2) {
            pageLinks.add(PageLink.builder().label("...").active(true).build());
        }

        // last 2 pages
        for (long i = Math.max(lastPage - 1, 3); i <= lastPage; i++) {
            PageLink.PageLinkBuilder b = PageLink.builder()
                    .url(path + joiner + "page=" + i)
                    .label(String.valueOf(i));
            if (currentPage.equals(i)) {
                b.active(true);
            }
            pageLinks.add(b.build());
        }

        // Next
        if (currentPage < lastPage) {
            pageLinks.add(PageLink.builder()
                    .url(nextPageUrl)
                    .label("Next " + nextSign)
                    .build());
        }

        return pageLinks;
    }

}
