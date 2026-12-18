-- HashtagCMS baseline schema for SQLite.
-- Translated from the PostgreSQL baseline (db/migration/postgresql/V1__baseline.sql): same
-- tables, columns, keys and foreign keys. Generated ids are INTEGER PRIMARY KEY AUTOINCREMENT
-- (their start values go into sqlite_sequence), and foreign keys and CHECK constraints sit
-- inside CREATE TABLE because SQLite cannot add them later. Foreign keys are DEFERRABLE
-- INITIALLY DEFERRED, checked at commit when PRAGMA foreign_keys is on.
--
-- Frozen once released: ship schema changes as V2__, V3__ ...

CREATE TABLE "categories" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "parent_id" bigint DEFAULT NULL,
  "site_id" bigint NOT NULL,
  "is_site_default" smallint DEFAULT '0',
  "is_root_category" smallint DEFAULT '0',
  "is_new" smallint DEFAULT '0',
  "has_wap" smallint DEFAULT '0',
  "wap_url" varchar(255) DEFAULT NULL,
  "link_rewrite" varchar(255) NOT NULL,
  "link_navigation" varchar(255) DEFAULT NULL,
  "link_rewrite_pattern" varchar(255) DEFAULT NULL,
  "controller_name" varchar(255) DEFAULT NULL,
  "has_some_special_module" smallint DEFAULT '0',
  "special_module_alias" varchar(255) DEFAULT NULL,
  "required_login" smallint DEFAULT '0',
  "insert_by" bigint NOT NULL,
  "update_by" bigint DEFAULT NULL,
  "publish_status" smallint DEFAULT '0',
  "read_count" bigint DEFAULT '0',
  "publish_at" timestamp NULL DEFAULT NULL,
  "expire_at" timestamp NULL DEFAULT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  CONSTRAINT "categories_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "category_gallery" (
  "gallery_id" bigint NOT NULL,
  "category_id" bigint NOT NULL,
  "position" integer DEFAULT NULL,
  CONSTRAINT "category_gallery_category_id_foreign" FOREIGN KEY ("category_id") REFERENCES "categories" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "category_gallery_gallery_id_foreign" FOREIGN KEY ("gallery_id") REFERENCES "galleries" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "category_langs" (
  "category_id" bigint NOT NULL,
  "lang_id" bigint NOT NULL,
  "name" varchar(128) NOT NULL,
  "title" varchar(128) NOT NULL,
  "excerpt" text,
  "content" text,
  "active_key" varchar(128) DEFAULT NULL,
  "third_party_mapping_key" varchar(255) DEFAULT NULL,
  "b2b_mapping" varchar(255) DEFAULT NULL,
  "is_external" smallint DEFAULT '0',
  "link_relation" varchar(255) DEFAULT NULL,
  "target" varchar(255) DEFAULT NULL,
  "meta_title" varchar(160) DEFAULT NULL,
  "meta_keywords" varchar(255) DEFAULT NULL,
  "meta_description" varchar(255) DEFAULT NULL,
  "meta_robots" varchar(255) DEFAULT NULL,
  "meta_canonical" varchar(255) DEFAULT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  PRIMARY KEY ("category_id", "lang_id"),
  CONSTRAINT "category_langs_link_relation_check" CHECK ("link_relation" IN ('alternate','author','bookmark','help','license','next','nofollow','noreferrer','prefetch','prev','search','tag')),
  CONSTRAINT "category_langs_target_check" CHECK ("target" IN ('_blank','_parent','_self','_top')),
  CONSTRAINT "category_langs_category_id_foreign" FOREIGN KEY ("category_id") REFERENCES "categories" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "category_site" (
  "category_id" bigint NOT NULL,
  "site_id" bigint NOT NULL,
  "platform_id" bigint NOT NULL,
  "theme_id" bigint DEFAULT NULL,
  "icon" varchar(255) DEFAULT NULL,
  "icon_css" varchar(255) DEFAULT NULL,
  "header_content" text,
  "footer_content" text,
  "exclude_in_listing" smallint DEFAULT '0',
  "position" integer DEFAULT NULL,
  "cache_category" varchar(100) DEFAULT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  PRIMARY KEY ("category_id", "platform_id", "site_id"),
  CONSTRAINT "category_site_category_id_foreign" FOREIGN KEY ("category_id") REFERENCES "categories" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "category_site_platform_id_foreign" FOREIGN KEY ("platform_id") REFERENCES "platforms" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "category_site_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "cities" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "country_id" bigint NOT NULL,
  "zone_id" bigint NOT NULL,
  "name" varchar(100) NOT NULL,
  "iso_code" varchar(7) DEFAULT NULL,
  "tax_behavior" smallint DEFAULT '0',
  "airport_name" varchar(256) DEFAULT NULL,
  "airport_code" varchar(20) DEFAULT NULL,
  "latitude" decimal(10,6) DEFAULT NULL,
  "longitude" decimal(10,6) DEFAULT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL
);

CREATE TABLE "cms_modules" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "name" varchar(255) NOT NULL,
  "controller_name" varchar(255) NOT NULL,
  "sub_title" varchar(100) DEFAULT NULL,
  "display_name" varchar(255) DEFAULT NULL,
  "parent_id" integer DEFAULT NULL,
  "icon_css" varchar(255) DEFAULT NULL,
  "package" varchar(50) DEFAULT NULL,
  "menu_group" varchar(50) DEFAULT NULL,
  "list_view_name" varchar(255) DEFAULT NULL,
  "edit_view_name" varchar(255) DEFAULT NULL,
  "position" integer DEFAULT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL
);

CREATE TABLE "cms_permissions" (
  "module_id" bigint NOT NULL,
  "user_id" bigint NOT NULL,
  "readonly" smallint DEFAULT '0',
  PRIMARY KEY ("user_id", "module_id"),
  CONSTRAINT "cms_permissions_module_id_foreign" FOREIGN KEY ("module_id") REFERENCES "cms_modules" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "cms_permissions_user_id_foreign" FOREIGN KEY ("user_id") REFERENCES "users" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "comments" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "parent_id" bigint DEFAULT NULL,
  "site_id" bigint NOT NULL,
  "name" varchar(255) NOT NULL,
  "email" varchar(255) NOT NULL,
  "category_id" bigint NOT NULL,
  "page_id" bigint DEFAULT NULL,
  "user_id" bigint DEFAULT NULL,
  "comment" text NOT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  CONSTRAINT "comments_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "contacts" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "site_id" bigint NOT NULL,
  "name" varchar(255) NOT NULL,
  "email" varchar(255) NOT NULL,
  "phone" varchar(16) DEFAULT NULL,
  "comment" text,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  CONSTRAINT "contacts_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "countries" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "zone_id" bigint NOT NULL,
  "currency_id" bigint DEFAULT NULL,
  "iso_code" varchar(255) NOT NULL,
  "call_prefix" integer DEFAULT NULL,
  "contains_states" smallint DEFAULT '0',
  "need_identification_number" smallint DEFAULT '0',
  "need_zip_code" smallint DEFAULT '0',
  "zip_code_format" varchar(12) DEFAULT NULL,
  "display_tax_label" smallint DEFAULT '0',
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL
);

CREATE TABLE "country_langs" (
  "country_id" bigint NOT NULL,
  "lang_id" bigint NOT NULL,
  "name" varchar(65) NOT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  PRIMARY KEY ("country_id", "lang_id"),
  CONSTRAINT "country_langs_country_id_foreign" FOREIGN KEY ("country_id") REFERENCES "countries" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "country_site" (
  "country_id" bigint NOT NULL,
  "site_id" bigint NOT NULL,
  PRIMARY KEY ("country_id", "site_id"),
  CONSTRAINT "country_site_country_id_foreign" FOREIGN KEY ("country_id") REFERENCES "countries" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "country_site_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "currencies" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "name" varchar(32) NOT NULL,
  "iso_code" varchar(3) NOT NULL,
  "iso_code_num" varchar(3) NOT NULL,
  "sign" varchar(255) NOT NULL,
  "blank" smallint DEFAULT '0',
  "format" smallint DEFAULT '0',
  "decimals" smallint DEFAULT NULL,
  "conversion_rate" decimal(13,6) NOT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL
);

CREATE TABLE "currency_site" (
  "currency_id" bigint NOT NULL,
  "site_id" bigint NOT NULL,
  "conversion_rate" decimal(13,6) DEFAULT '1.000000',
  "markup" integer DEFAULT '0',
  "markup_type" varchar(255) DEFAULT 'Fixed',
  PRIMARY KEY ("currency_id", "site_id"),
  CONSTRAINT "currency_site_markup_type_check" CHECK ("markup_type" IN ('Percent','Fixed')),
  CONSTRAINT "currency_site_currency_id_foreign" FOREIGN KEY ("currency_id") REFERENCES "currencies" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "currency_site_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "failed_jobs" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "uuid" varchar(255) NOT NULL,
  "connection" text NOT NULL,
  "queue" text NOT NULL,
  "payload" text NOT NULL,
  "exception" text NOT NULL,
  "failed_at" timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE "festivals" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "site_id" bigint NOT NULL,
  "name" varchar(255) NOT NULL,
  "image" varchar(255) DEFAULT NULL,
  "body_css" varchar(255) DEFAULT NULL,
  "lottie" varchar(255) DEFAULT NULL,
  "width" varchar(50) DEFAULT '100%',
  "height" varchar(50) DEFAULT '100%',
  "background" varchar(50) DEFAULT 'transparent',
  "speed" integer DEFAULT '1',
  "position_css" varchar(50) DEFAULT 'absolute',
  "top" varchar(50) DEFAULT '0',
  "left" varchar(50) DEFAULT '0',
  "z_index" integer DEFAULT '99999',
  "play_mode" varchar(50) DEFAULT 'normal',
  "direction" smallint DEFAULT '1',
  "autoplay" smallint DEFAULT '1',
  "loop" smallint DEFAULT '1',
  "hover" smallint DEFAULT '0',
  "controls" smallint DEFAULT '0',
  "hide_on_complete" smallint DEFAULT '1',
  "extra" text,
  "start_date" timestamp NOT NULL,
  "end_date" timestamp NOT NULL,
  "publish_status" smallint DEFAULT '0',
  "position" integer DEFAULT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  CONSTRAINT "festivals_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "galleries" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "site_id" bigint NOT NULL,
  "path" varchar(255) NOT NULL,
  "media_type" varchar(50) NOT NULL,
  "group_name" varchar(50) DEFAULT NULL,
  "media_key" varchar(50) DEFAULT NULL,
  "position" integer DEFAULT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  CONSTRAINT "galleries_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "gallery_page" (
  "gallery_id" bigint NOT NULL,
  "page_id" bigint NOT NULL,
  "position" integer DEFAULT NULL,
  CONSTRAINT "gallery_page_gallery_id_foreign" FOREIGN KEY ("gallery_id") REFERENCES "galleries" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "gallery_page_page_id_foreign" FOREIGN KEY ("page_id") REFERENCES "pages" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "gallery_tag" (
  "gallery_id" bigint NOT NULL,
  "tag_id" bigint NOT NULL,
  PRIMARY KEY ("gallery_id", "tag_id"),
  CONSTRAINT "gallery_tag_gallery_id_foreign" FOREIGN KEY ("gallery_id") REFERENCES "galleries" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "gallery_tag_tag_id_foreign" FOREIGN KEY ("tag_id") REFERENCES "tags" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "hook_site" (
  "hook_id" bigint NOT NULL,
  "site_id" bigint NOT NULL,
  PRIMARY KEY ("hook_id", "site_id"),
  CONSTRAINT "hook_site_hook_id_foreign" FOREIGN KEY ("hook_id") REFERENCES "hooks" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "hook_site_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "hooks" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "name" varchar(64) NOT NULL,
  "alias" varchar(64) NOT NULL,
  "direction" varchar(255) DEFAULT NULL,
  "description" text,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  CONSTRAINT "hooks_direction_check" CHECK ("direction" IN ('vertical','horizotnal'))
);

CREATE TABLE "lang_site" (
  "site_id" bigint NOT NULL,
  "lang_id" bigint NOT NULL,
  "position" integer DEFAULT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  PRIMARY KEY ("lang_id", "site_id"),
  CONSTRAINT "lang_site_lang_id_foreign" FOREIGN KEY ("lang_id") REFERENCES "langs" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "lang_site_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "langs" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "name" varchar(40) NOT NULL,
  "iso_code" char(2) NOT NULL,
  "language_code" varchar(5) NOT NULL,
  "date_format_lite" varchar(32) DEFAULT 'Y-m-d',
  "date_format_full" varchar(32) DEFAULT 'Y-m-d H:i:s',
  "is_rtl" smallint DEFAULT '0',
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL
);

CREATE TABLE "logs" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "site_id" bigint NOT NULL,
  "user_id" bigint NOT NULL,
  "module_id" bigint DEFAULT NULL,
  "record_id" bigint DEFAULT NULL,
  "action_performed" varchar(60) NOT NULL,
  "query" text,
  "executed_query" text,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL
);

CREATE TABLE "menu_manager_langs" (
  "menu_manager_id" bigint NOT NULL,
  "lang_id" bigint NOT NULL,
  "name" varchar(255) NOT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  PRIMARY KEY ("menu_manager_id", "lang_id"),
  CONSTRAINT "menu_manager_langs_menu_manager_id_foreign" FOREIGN KEY ("menu_manager_id") REFERENCES "menu_managers" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "menu_managers" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "site_id" bigint NOT NULL,
  "menu_group" varchar(60) NOT NULL,
  "parent_id" bigint DEFAULT NULL,
  "link_rewrite" varchar(255) DEFAULT NULL,
  "position" integer DEFAULT NULL,
  "menu_type" varchar(255) DEFAULT 'link',
  "module_alias" varchar(150) DEFAULT NULL,
  "module_tag" varchar(150) DEFAULT NULL,
  "publish_status" smallint DEFAULT '1',
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  CONSTRAINT "menu_managers_menu_type_check" CHECK ("menu_type" IN ('link','module')),
  CONSTRAINT "menu_managers_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "microsites" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "site_id" bigint NOT NULL,
  "name" varchar(255) NOT NULL,
  "link_rewrite" varchar(255) NOT NULL,
  "home_url" varchar(255) NOT NULL,
  "logo" varchar(255) DEFAULT NULL,
  "logo2" varchar(255) DEFAULT NULL,
  "header_content" text,
  "footer_content" text,
  "meta_title" text,
  "meta_keywords" text,
  "meta_description" text,
  "meta_robots" text,
  "channel" varchar(100) DEFAULT NULL,
  "login_url" varchar(255) DEFAULT NULL,
  "revalidate" smallint DEFAULT '0',
  "publish_status" smallint DEFAULT '0',
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  CONSTRAINT "microsites_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "module_prop_langs" (
  "module_prop_id" bigint NOT NULL,
  "lang_id" bigint NOT NULL,
  "value" varchar(500) NOT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  PRIMARY KEY ("module_prop_id", "lang_id"),
  CONSTRAINT "module_prop_langs_module_prop_id_foreign" FOREIGN KEY ("module_prop_id") REFERENCES "module_props" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "module_props" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "module_id" bigint NOT NULL,
  "site_id" bigint NOT NULL,
  "platform_id" bigint NOT NULL,
  "name" varchar(100) NOT NULL,
  "group" varchar(100) DEFAULT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  CONSTRAINT "module_props_module_id_foreign" FOREIGN KEY ("module_id") REFERENCES "modules" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "module_props_platform_id_foreign" FOREIGN KEY ("platform_id") REFERENCES "platforms" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "module_props_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "module_site" (
  "site_id" bigint NOT NULL,
  "microsite_id" bigint NOT NULL DEFAULT '0',
  "platform_id" bigint NOT NULL,
  "category_id" bigint NOT NULL,
  "hook_id" bigint NOT NULL,
  "module_id" bigint NOT NULL,
  "position" integer DEFAULT NULL,
  "publish_status" smallint DEFAULT '0',
  "insert_by" bigint NOT NULL,
  "update_by" bigint DEFAULT NULL,
  "approved_by" bigint DEFAULT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  PRIMARY KEY ("site_id", "platform_id", "category_id", "hook_id", "module_id"),
  CONSTRAINT "module_site_category_id_foreign" FOREIGN KEY ("category_id") REFERENCES "categories" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "module_site_hook_id_foreign" FOREIGN KEY ("hook_id") REFERENCES "hooks" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "module_site_module_id_foreign" FOREIGN KEY ("module_id") REFERENCES "modules" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "module_site_platform_id_foreign" FOREIGN KEY ("platform_id") REFERENCES "platforms" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "module_site_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "module_types" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "name" varchar(60) NOT NULL,
  "label" varchar(100) DEFAULT NULL,
  "icon" varchar(60) DEFAULT NULL,
  "description" text,
  "field_hint" varchar(200) DEFAULT NULL,
  "placeholder" varchar(200) DEFAULT NULL,
  "publish_status" smallint NOT NULL DEFAULT '1',
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL
);

CREATE TABLE "modules" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "site_id" bigint NOT NULL,
  "name" varchar(60) NOT NULL,
  "alias" varchar(60) NOT NULL,
  "linked_module" varchar(60) DEFAULT NULL,
  "view_name" varchar(200) NOT NULL,
  "data_type" varchar(100) NOT NULL,
  "query_statement" text,
  "query_as" varchar(255) DEFAULT NULL,
  "data_handler" text,
  "data_key_map" text,
  "description" text,
  "is_mandatory" smallint DEFAULT '0',
  "method_type" varchar(255) DEFAULT NULL,
  "service_params" varchar(255) DEFAULT NULL,
  "headers" text,
  "individual_cache" smallint DEFAULT '0',
  "cache_group" varchar(100) DEFAULT NULL,
  "is_seo_module" smallint DEFAULT '0',
  "live_edit" smallint DEFAULT '0',
  "shared" smallint DEFAULT '0',
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  CONSTRAINT "modules_query_as_check" CHECK ("query_as" IN ('','param','data')),
  CONSTRAINT "modules_method_type_check" CHECK ("method_type" IN ('GET','POST','PUT','DELETE')),
  CONSTRAINT "modules_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "page_langs" (
  "page_id" bigint NOT NULL,
  "lang_id" bigint NOT NULL,
  "name" varchar(128) NOT NULL,
  "title" varchar(128) NOT NULL,
  "description" text,
  "page_content" text NOT NULL,
  "link_relation" varchar(255) DEFAULT NULL,
  "target" varchar(255) DEFAULT NULL,
  "active_key" varchar(128) DEFAULT NULL,
  "meta_title" varchar(160) DEFAULT NULL,
  "meta_keywords" varchar(255) DEFAULT NULL,
  "meta_description" varchar(255) DEFAULT NULL,
  "meta_robots" varchar(255) DEFAULT NULL,
  "meta_canonical" varchar(255) DEFAULT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  PRIMARY KEY ("page_id", "lang_id"),
  CONSTRAINT "page_langs_link_relation_check" CHECK ("link_relation" IN ('alternate','author','bookmark','help','license','next','nofollow','noreferrer','prefetch','prev','search','tag')),
  CONSTRAINT "page_langs_target_check" CHECK ("target" IN ('_blank','_parent','_self','_top')),
  CONSTRAINT "page_langs_page_id_foreign" FOREIGN KEY ("page_id") REFERENCES "pages" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "pages" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "parent_id" bigint DEFAULT NULL,
  "site_id" bigint NOT NULL,
  "microsite_id" bigint DEFAULT '0',
  "platform_id" bigint DEFAULT NULL,
  "category_id" bigint DEFAULT NULL,
  "alias" varchar(60) DEFAULT NULL,
  "exclude_in_listing" smallint DEFAULT '0',
  "content_type" varchar(255) NOT NULL DEFAULT 'page',
  "position" smallint DEFAULT '0',
  "link_rewrite" varchar(255) NOT NULL,
  "link_navigation" varchar(255) DEFAULT NULL,
  "menu_placement" varchar(100) DEFAULT 'bottom',
  "header_content" text,
  "footer_content" text,
  "insert_by" bigint NOT NULL,
  "update_by" bigint DEFAULT NULL,
  "enable_comments" smallint DEFAULT '0',
  "required_login" smallint DEFAULT '0',
  "publish_status" smallint DEFAULT '0',
  "read_count" bigint DEFAULT '0',
  "publish_at" timestamp NULL DEFAULT NULL,
  "expire_at" timestamp NULL DEFAULT NULL,
  "attachment" varchar(255) DEFAULT NULL,
  "img" varchar(500) DEFAULT NULL,
  "author" varchar(255) DEFAULT NULL,
  "content_source" varchar(255) DEFAULT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  CONSTRAINT "pages_content_type_check" CHECK ("content_type" IN ('page','blog')),
  CONSTRAINT "pages_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "password_reset_tokens" (
  "email" varchar(255) NOT NULL,
  "token" varchar(255) NOT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  PRIMARY KEY ("email")
);

CREATE TABLE "password_resets" (
  "email" varchar(255) NOT NULL,
  "token" varchar(255) NOT NULL,
  "created_at" timestamp NULL DEFAULT NULL
);

CREATE TABLE "permission_role" (
  "permission_id" bigint NOT NULL,
  "role_id" bigint NOT NULL,
  PRIMARY KEY ("permission_id", "role_id"),
  CONSTRAINT "permission_role_permission_id_foreign" FOREIGN KEY ("permission_id") REFERENCES "permissions" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "permission_role_role_id_foreign" FOREIGN KEY ("role_id") REFERENCES "roles" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "permissions" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "name" varchar(255) NOT NULL,
  "label" varchar(255) DEFAULT NULL,
  "description" text,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL
);

CREATE TABLE "personal_access_tokens" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "tokenable_type" varchar(255) NOT NULL,
  "tokenable_id" bigint NOT NULL,
  "name" varchar(255) NOT NULL,
  "token" varchar(64) NOT NULL,
  "abilities" text,
  "last_used_at" timestamp NULL DEFAULT NULL,
  "expires_at" timestamp NULL DEFAULT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL
);

CREATE TABLE "platform_site" (
  "platform_id" bigint NOT NULL,
  "site_id" bigint NOT NULL,
  PRIMARY KEY ("platform_id", "site_id"),
  CONSTRAINT "platform_site_platform_id_foreign" FOREIGN KEY ("platform_id") REFERENCES "platforms" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "platform_site_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "platforms" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "name" varchar(100) NOT NULL,
  "link_rewrite" varchar(100) NOT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL
);

CREATE TABLE "role_user" (
  "role_id" bigint NOT NULL,
  "user_id" bigint NOT NULL,
  PRIMARY KEY ("role_id", "user_id"),
  CONSTRAINT "role_user_role_id_foreign" FOREIGN KEY ("role_id") REFERENCES "roles" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "role_user_user_id_foreign" FOREIGN KEY ("user_id") REFERENCES "users" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "roles" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "name" varchar(255) NOT NULL,
  "label" varchar(255) DEFAULT NULL,
  "description" text,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL
);

CREATE TABLE "sessions" (
  "id" varchar(255) NOT NULL,
  "user_id" bigint DEFAULT NULL,
  "ip_address" varchar(45) DEFAULT NULL,
  "user_agent" text,
  "payload" text NOT NULL,
  "last_activity" integer NOT NULL,
  PRIMARY KEY ("id")
);

CREATE TABLE "site_langs" (
  "site_id" bigint NOT NULL,
  "lang_id" bigint NOT NULL,
  "title" varchar(255) NOT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  PRIMARY KEY ("site_id", "lang_id"),
  CONSTRAINT "site_langs_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "site_props" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "site_id" bigint NOT NULL,
  "platform_id" bigint NOT NULL,
  "name" varchar(100) NOT NULL,
  "value" text NOT NULL,
  "group_name" varchar(60) DEFAULT NULL,
  "is_public" smallint DEFAULT '0',
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  CONSTRAINT "site_props_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "site_user" (
  "site_id" bigint NOT NULL,
  "user_id" bigint NOT NULL,
  CONSTRAINT "site_user_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "site_zone" (
  "zone_id" bigint NOT NULL,
  "site_id" bigint NOT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  PRIMARY KEY ("zone_id", "site_id"),
  CONSTRAINT "site_zone_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED,
  CONSTRAINT "site_zone_zone_id_foreign" FOREIGN KEY ("zone_id") REFERENCES "zones" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "sites" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "name" varchar(100) NOT NULL,
  "category_id" bigint DEFAULT NULL,
  "theme_id" bigint DEFAULT NULL,
  "platform_id" bigint DEFAULT NULL,
  "lang_id" bigint DEFAULT '1',
  "country_id" bigint DEFAULT '1',
  "currency_id" bigint DEFAULT '1',
  "under_maintenance" smallint DEFAULT '0',
  "domain" varchar(255) NOT NULL,
  "context" varchar(40) NOT NULL,
  "favicon" varchar(255) DEFAULT NULL,
  "lang_count" integer DEFAULT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL
);

CREATE TABLE "static_module_content_langs" (
  "static_module_content_id" bigint NOT NULL,
  "lang_id" bigint NOT NULL,
  "title" varchar(255) NOT NULL,
  "content" text NOT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  PRIMARY KEY ("static_module_content_id", "lang_id"),
  CONSTRAINT "static_module_content_langs_static_module_content_id_foreign" FOREIGN KEY ("static_module_content_id") REFERENCES "static_module_contents" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "static_module_contents" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "site_id" bigint NOT NULL,
  "insert_by" bigint NOT NULL,
  "update_by" bigint NOT NULL,
  "alias" varchar(60) NOT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  CONSTRAINT "static_module_contents_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "subscribers" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "site_id" bigint NOT NULL,
  "email" varchar(255) NOT NULL,
  "name" varchar(255) DEFAULT NULL,
  "subscribed_for" varchar(255) DEFAULT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  CONSTRAINT "subscribers_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "sync_queue_jobs" (
  "id" varchar(100) NOT NULL,
  "class" varchar(255) NOT NULL,
  "data" text NOT NULL,
  "attempts" integer NOT NULL DEFAULT '0',
  "max_attempts" integer NOT NULL DEFAULT '3',
  "status" varchar(255) NOT NULL DEFAULT 'pending',
  "error" text,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  PRIMARY KEY ("id"),
  CONSTRAINT "sync_queue_jobs_status_check" CHECK ("status" IN ('pending','processing','completed','failed'))
);

CREATE TABLE "tags" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "name" varchar(100) NOT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL
);

CREATE TABLE "themes" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "site_id" bigint NOT NULL,
  "name" varchar(60) NOT NULL,
  "alias" varchar(60) NOT NULL,
  "directory" varchar(60) NOT NULL,
  "body_class" varchar(255) DEFAULT NULL,
  "img_preview" varchar(255) DEFAULT NULL,
  "skeleton" text NOT NULL,
  "header_content" text,
  "footer_content" text,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  CONSTRAINT "themes_site_id_foreign" FOREIGN KEY ("site_id") REFERENCES "sites" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "user_profiles" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "user_id" bigint NOT NULL,
  "father_name" varchar(255) DEFAULT NULL,
  "mother_name" varchar(255) DEFAULT NULL,
  "id_card_type" varchar(255) DEFAULT NULL,
  "id_card_number" varchar(50) DEFAULT NULL,
  "mobile" varchar(50) NOT NULL,
  "date_of_birth" date DEFAULT NULL,
  "gender" varchar(20) DEFAULT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL,
  CONSTRAINT "user_profiles_user_id_foreign" FOREIGN KEY ("user_id") REFERENCES "users" ("id") ON DELETE CASCADE DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE "users" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "name" varchar(255) NOT NULL,
  "email" varchar(255) NOT NULL,
  "email_verified_at" timestamp NULL DEFAULT NULL,
  "password" varchar(255) NOT NULL,
  "remember_token" varchar(100) DEFAULT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "facebook_user_id" varchar(255) DEFAULT NULL,
  "google_user_id" varchar(255) DEFAULT NULL,
  "user_type" varchar(255) NOT NULL DEFAULT 'Visitor',
  "deleted_at" timestamp NULL DEFAULT NULL,
  CONSTRAINT "users_user_type_check" CHECK ("user_type" IN ('Visitor','Staff'))
);

CREATE TABLE "zones" (
  "id" INTEGER PRIMARY KEY AUTOINCREMENT,
  "name" varchar(65) NOT NULL,
  "created_at" timestamp NULL DEFAULT NULL,
  "updated_at" timestamp NULL DEFAULT NULL,
  "deleted_at" timestamp NULL DEFAULT NULL
);

CREATE INDEX "categories_site_id_foreign" ON "categories" ("site_id");
CREATE INDEX "category_gallery_gallery_id_foreign" ON "category_gallery" ("gallery_id");
CREATE INDEX "category_gallery_category_id_foreign" ON "category_gallery" ("category_id");
CREATE INDEX "category_site_platform_id_foreign" ON "category_site" ("platform_id");
CREATE INDEX "category_site_site_id_foreign" ON "category_site" ("site_id");
CREATE INDEX "cms_permissions_module_id_foreign" ON "cms_permissions" ("module_id");
CREATE INDEX "comments_site_id_foreign" ON "comments" ("site_id");
CREATE INDEX "contacts_site_id_foreign" ON "contacts" ("site_id");
CREATE INDEX "country_site_site_id_foreign" ON "country_site" ("site_id");
CREATE INDEX "currency_site_site_id_foreign" ON "currency_site" ("site_id");
CREATE UNIQUE INDEX "failed_jobs_uuid_unique" ON "failed_jobs" ("uuid");
CREATE INDEX "festivals_site_id_foreign" ON "festivals" ("site_id");
CREATE INDEX "gallery_page_gallery_id_foreign" ON "gallery_page" ("gallery_id");
CREATE INDEX "gallery_page_page_id_foreign" ON "gallery_page" ("page_id");
CREATE INDEX "gallery_tag_tag_id_foreign" ON "gallery_tag" ("tag_id");
CREATE INDEX "hook_site_site_id_foreign" ON "hook_site" ("site_id");
CREATE INDEX "lang_site_site_id_foreign" ON "lang_site" ("site_id");
CREATE INDEX "menu_managers_site_id_foreign" ON "menu_managers" ("site_id");
CREATE INDEX "microsites_site_id_foreign" ON "microsites" ("site_id");
CREATE UNIQUE INDEX "module_props_module_site_platform_name_group_unique" ON "module_props" ("module_id", "site_id", "platform_id", "name", "group", "deleted_at");
CREATE INDEX "module_props_site_id_foreign" ON "module_props" ("site_id");
CREATE INDEX "module_props_platform_id_foreign" ON "module_props" ("platform_id");
CREATE INDEX "module_platform_site_idx" ON "module_props" ("module_id", "site_id", "platform_id");
CREATE INDEX "module_site_platform_id_foreign" ON "module_site" ("platform_id");
CREATE INDEX "module_site_category_id_foreign" ON "module_site" ("category_id");
CREATE INDEX "module_site_hook_id_foreign" ON "module_site" ("hook_id");
CREATE INDEX "module_site_module_id_foreign" ON "module_site" ("module_id");
CREATE UNIQUE INDEX "module_types_name_deleted_at_unique" ON "module_types" ("name", "deleted_at");
CREATE INDEX "modules_site_id_foreign" ON "modules" ("site_id");
CREATE INDEX "pages_site_id_foreign" ON "pages" ("site_id");
CREATE INDEX "password_resets_email_index" ON "password_resets" ("email");
CREATE INDEX "permission_role_role_id_foreign" ON "permission_role" ("role_id");
CREATE UNIQUE INDEX "personal_access_tokens_token_unique" ON "personal_access_tokens" ("token");
CREATE INDEX "personal_access_tokens_tokenable_type_tokenable_id_index" ON "personal_access_tokens" ("tokenable_type", "tokenable_id");
CREATE INDEX "platform_site_site_id_foreign" ON "platform_site" ("site_id");
CREATE INDEX "site_user_site_id_foreign" ON "site_user" ("site_id");
CREATE INDEX "galleries_site_id_foreign" ON "galleries" ("site_id");
CREATE INDEX "role_user_user_id_foreign" ON "role_user" ("user_id");
CREATE INDEX "sessions_user_id_index" ON "sessions" ("user_id");
CREATE INDEX "sessions_last_activity_index" ON "sessions" ("last_activity");
CREATE UNIQUE INDEX "site_props_site_platform_name_group_unique" ON "site_props" ("site_id", "platform_id", "name", "group_name", "deleted_at");
CREATE INDEX "site_zone_site_id_foreign" ON "site_zone" ("site_id");
CREATE INDEX "static_module_contents_site_id_foreign" ON "static_module_contents" ("site_id");
CREATE INDEX "subscribers_site_id_foreign" ON "subscribers" ("site_id");
CREATE INDEX "sync_queue_jobs_status_index" ON "sync_queue_jobs" ("status");
CREATE INDEX "sync_queue_jobs_created_at_index" ON "sync_queue_jobs" ("created_at");
CREATE UNIQUE INDEX "tags_name_deleted_at_unique" ON "tags" ("name", "deleted_at");
CREATE INDEX "tags_name_index" ON "tags" ("name");
CREATE INDEX "themes_site_id_foreign" ON "themes" ("site_id");
CREATE INDEX "user_profiles_user_id_foreign" ON "user_profiles" ("user_id");
CREATE UNIQUE INDEX "users_email_deleted_at_unique" ON "users" ("email", "deleted_at");

-- Start values of the generated ids, as in the MySQL and PostgreSQL baselines.
INSERT INTO sqlite_sequence (name, seq) VALUES ('categories', 4999);
INSERT INTO sqlite_sequence (name, seq) VALUES ('cities', 7701);
INSERT INTO sqlite_sequence (name, seq) VALUES ('cms_modules', 5003);
INSERT INTO sqlite_sequence (name, seq) VALUES ('comments', 2);
INSERT INTO sqlite_sequence (name, seq) VALUES ('contacts', 1);
INSERT INTO sqlite_sequence (name, seq) VALUES ('countries', 245);
INSERT INTO sqlite_sequence (name, seq) VALUES ('currencies', 20);
INSERT INTO sqlite_sequence (name, seq) VALUES ('hooks', 10);
INSERT INTO sqlite_sequence (name, seq) VALUES ('langs', 1);
INSERT INTO sqlite_sequence (name, seq) VALUES ('logs', 1);
INSERT INTO sqlite_sequence (name, seq) VALUES ('module_types', 7);
INSERT INTO sqlite_sequence (name, seq) VALUES ('modules', 4999);
INSERT INTO sqlite_sequence (name, seq) VALUES ('pages', 4999);
INSERT INTO sqlite_sequence (name, seq) VALUES ('permissions', 5);
INSERT INTO sqlite_sequence (name, seq) VALUES ('platforms', 4);
INSERT INTO sqlite_sequence (name, seq) VALUES ('roles', 6);
INSERT INTO sqlite_sequence (name, seq) VALUES ('site_props', 3);
INSERT INTO sqlite_sequence (name, seq) VALUES ('sites', 1);
INSERT INTO sqlite_sequence (name, seq) VALUES ('static_module_contents', 4999);
INSERT INTO sqlite_sequence (name, seq) VALUES ('subscribers', 1);
INSERT INTO sqlite_sequence (name, seq) VALUES ('themes', 4999);
INSERT INTO sqlite_sequence (name, seq) VALUES ('users', 7);
INSERT INTO sqlite_sequence (name, seq) VALUES ('zones', 9);

-- Durable background jobs (site clone, language copy). scheduled_tasks is db-scheduler's queue:
-- one row per pending job, claimed by one server at a time and handed to another if that server
-- stops sending heartbeats. background_jobs keeps each job's status, progress and results for the
-- admin to read from any server; finished rows are removed after htcms.jobs.retention-days.
CREATE TABLE scheduled_tasks (
    task_name            varchar(100) NOT NULL,
    task_instance        varchar(100) NOT NULL,
    task_data            blob,
    execution_time       timestamp    NOT NULL,
    picked               boolean      NOT NULL,
    picked_by            varchar(50),
    last_success         timestamp,
    last_failure         timestamp,
    consecutive_failures int,
    last_heartbeat       timestamp,
    version              bigint       NOT NULL,
    priority             smallint,
    PRIMARY KEY (task_name, task_instance)
);
CREATE INDEX scheduled_tasks_execution_time_idx ON scheduled_tasks (execution_time);
CREATE INDEX scheduled_tasks_last_heartbeat_idx ON scheduled_tasks (last_heartbeat);
CREATE INDEX scheduled_tasks_priority_execution_time_idx ON scheduled_tasks (priority DESC, execution_time ASC);

CREATE TABLE background_jobs (
    id           varchar(64)  NOT NULL,
    job_type     varchar(40)  NOT NULL,
    status       varchar(20)  NOT NULL,
    payload      text,
    step         int          NOT NULL DEFAULT 0,
    total_steps  int          NOT NULL DEFAULT 0,
    step_name    varchar(100),
    step_message varchar(255),
    results      text,
    message      text,
    attempts     int          NOT NULL DEFAULT 0,
    created_by   bigint,
    created_at   timestamp,
    started_at   timestamp,
    finished_at  timestamp,
    updated_at   timestamp,
    PRIMARY KEY (id)
);
CREATE INDEX background_jobs_status_updated_idx ON background_jobs (status, updated_at);

-- The module form's Data Type list: PHP's seven default module types.
INSERT INTO module_types (name, label, icon, description, field_hint, placeholder, publish_status, created_at, updated_at)
VALUES ('Static', 'Static Content', 'fa fa-database', 'Reads data from the static_module_contents table. Enter the CONTENT_ALIAS value in the Data Handler field to identify which static content to load.', 'Data Handler → CONTENT_ALIAS', 'e.g. HERO_BANNER_CONTENT', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO module_types (name, label, icon, description, field_hint, placeholder, publish_status, created_at, updated_at)
VALUES ('Query', 'Database Query', 'fa fa-code', 'Write a raw MySQL SELECT query directly in the Data Handler field. The system will execute it and pass the result set to the view.', 'Data Handler → MySQL query', 'e.g. SELECT * FROM articles WHERE site_id=:site_id AND status=1', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO module_types (name, label, icon, description, field_hint, placeholder, publish_status, created_at, updated_at)
VALUES ('Service', 'External Service (API)', 'fa fa-globe', 'Write the external service/API URL in the Data Handler field. The system will call that endpoint and pass the JSON response to the view.', 'Data Handler → Service URL', 'e.g. https://api.example.com/v1/articles', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO module_types (name, label, icon, description, field_hint, placeholder, publish_status, created_at, updated_at)
VALUES ('Custom', 'Custom Logic', 'fa fa-puzzle-piece', 'Renders the module view directly. A PHP class reference is optional — if provided, its return value is passed to the view as data.', 'Data Handler → Class reference (optional)', 'e.g. App\Handlers\MyHandler', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO module_types (name, label, icon, description, field_hint, placeholder, publish_status, created_at, updated_at)
VALUES ('QueryService', 'Query + Service', 'fa fa-exchange', 'Hybrid type: put the external service URL in the Data Handler field, and write the MySQL query in the Query field.', 'Data Handler → URL  |  Query → MySQL', 'e.g. https://api.example.com/v1/search', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO module_types (name, label, icon, description, field_hint, placeholder, publish_status, created_at, updated_at)
VALUES ('UrlService', 'URL Service', 'fa fa-link', 'Similar to Service, but automatically reads parameters from the current request URL and appends them to the API call.', 'Data Handler → Service URL (URL params auto-injected)', 'e.g. https://api.example.com/v1/detail', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO module_types (name, label, icon, description, field_hint, placeholder, publish_status, created_at, updated_at)
VALUES ('ServiceLater', 'Lazy Load Service', 'fa fa-clock-o', 'The system will not call the API immediately. Instead, it passes the service URL directly to the view so the frontend can call it on demand.', 'Data Handler → Service URL (passed to view, not called)', 'e.g. https://api.example.com/v1/products', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
