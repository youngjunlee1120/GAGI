package com.exam.gagi.service.impl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.PutObjectRequest;
import com.exam.gagi.dao.ProductDao;
import com.exam.gagi.model.Category;
import com.exam.gagi.model.ItemImage;
import com.exam.gagi.model.Items;
import com.exam.gagi.model.MainItemDTO;
import com.exam.gagi.pager.MyPagePager;
import com.exam.gagi.pager.SearchPager;
import com.exam.gagi.service.ProductService;

@Service
public class ProductServiceImpl implements ProductService {

	@Autowired
	ProductDao dao;

	// R2 연동을 위해 추가
	@Autowired
	private AmazonS3 amazonS3;

	// 본인의 R2 버킷 이름으로 변경해야 합니다.
	private final String BUCKET_NAME = "gagimarket";

	/**
	 * 패이지네이션 추가 by 한수원
	 */
	@Override // 로그인한 유저가 등록한 리스트 조회
	public List<Items> list(int id, MyPagePager pager) {

		pager.setUserId(id);

		int total = dao.countByUserId(pager);
		pager.setTotal(total);

		return dao.list(pager);
	}

	@Transactional
	@Override // 추가
	public void add(Items item) {
		dao.add(item);
		for (ItemImage itemImage : item.getItemImages()) {
			itemImage.setItemId(item.getId());
			dao.addItemImage(itemImage);
		}
	}

	@Override
	public int delete(int id, int userId) {
		Map<String, Object> param = new HashMap<>();
		param.put("id", id);
		param.put("userId", userId);
		// param.put("deletedAt", new java.sql.Timestamp(System.currentTimeMillis()));

		int affectedRows = dao.delete(param);
		if (affectedRows == 0) {
			throw new RuntimeException("삭제 권한이 없거나 이미 삭제된 상품입니다.");
		}
		return affectedRows;

	}

	@Override
	public Items item(int id) {
		Items item = dao.item(id);
		if (item != null) {
			List<ItemImage> image = dao.ImageList(id);
			item.setItemImages(image);
		}

		return item;

	}

	@Transactional
	@Override
	public void update(Items item, MultipartFile[] uploadFile, String mainImageIndex) {
		// final String uploadPath = "d:/upload/"; // R2 사용으로 주석 처리

		// 1. 상품 기본 정보 업데이트
		dao.update(item);

		        // 2. 새로운 이미지 파일 업로드 처리

		        List<ItemImage> newImages = new ArrayList<>();

		        if (uploadFile != null && uploadFile.length > 0) {

		            for (MultipartFile file : uploadFile) {

		                if (file.isEmpty()) {

		                    continue;

		                }

		

		                String filename = file.getOriginalFilename();

		                String uuid = UUID.randomUUID().toString().replaceAll("-", "");

		                String savedName = uuid + "_" + filename;

		

		                try {

		                    // R2에 업로드

		                    ObjectMetadata metadata = new ObjectMetadata();

		                    metadata.setContentLength(file.getSize());

		                    metadata.setContentType(file.getContentType());

		                    amazonS3.putObject(new PutObjectRequest(BUCKET_NAME, savedName, file.getInputStream(), metadata));

		

		                    ItemImage image = new ItemImage();

		                    image.setFileName(savedName);

		                    image.setImageUrl(savedName); // ORA-17004 (imageUrl) 방지

		                    image.setUuid(uuid); // ORA-17004 (uuid) 방지

		                    image.setItemId(item.getId());

		                    image.setSortOrder(2); // 기본값은 대표 이미지 아님

		

		                    dao.addItemImage(image);

		                    newImages.add(image);

		

		                } catch (com.amazonaws.AmazonServiceException e) {

		                    System.err.println("R2 서비스 에러: " + e.getMessage());

		                    System.err.println("HTTP Status: " + e.getStatusCode() + ", AWS Error Code: " + e.getErrorCode());

		                    e.printStackTrace();

		                } catch (com.amazonaws.SdkClientException e) {

		                    System.err.println("R2 클라이언트 에러: " + e.getMessage());

		                    e.printStackTrace();

		                } catch (IllegalStateException | java.io.IOException e) {

		                    e.printStackTrace();

		                }

		            }

		        }

		// 3. 대표 이미지 설정
		if (mainImageIndex != null && !mainImageIndex.isEmpty()) {
			// 먼저 해당 상품의 모든 이미지를 일반 이미지로 설정
			dao.unsetMainImage(item.getId());

			if (mainImageIndex.startsWith("new_")) {
				// 새로 업로드된 이미지 중 하나를 대표 이미지로 설정
				try {
					int newImageIdx = Integer.parseInt(mainImageIndex.substring(4));
					if (newImageIdx >= 0 && newImageIdx < newImages.size()) {
						int newImageId = newImages.get(newImageIdx).getId();
						dao.setMainImage(newImageId);
					}
				} catch (NumberFormatException e) {
					e.printStackTrace();
				}
			} else {
				// 기존 이미지를 대표 이미지로 설정
				try {
					int existingImageId = Integer.parseInt(mainImageIndex);
					dao.setMainImage(existingImageId);
				} catch (NumberFormatException e) {
					e.printStackTrace();
				}
			}
		}
	}

	@Override
	public List<Items> totalList(MyPagePager pager) {
		return dao.totalList(pager);
	}

	@Override
	public List<Category> getCategory() {
		return dao.getCategory();
	}

	// 재고 증감 메서드
	@Transactional
	@Override
	public void changeAmount(int itemId, int amountChange) {
		Map<String, Object> params = new HashMap<String, Object>();
		params.put("id", itemId);
		params.put("amount", amountChange);

		int affectedRows = dao.changeAmount(params);

		if (affectedRows == 0) {
			throw new IllegalStateException("재고 부족으로 변경 실패");
		}
	}

	// 테스트용 상품+이미지 등록
	@Transactional
	@Override
	public void addWithImage(Items item) {
		System.out.println("### SERVICE: 서비스 시작 시점 이미지 리스트 사이즈: "
				+ (item.getItemImages() != null ? item.getItemImages().size() : "null"));
		dao.add(item);
		System.out.println("### DEBUG: 상품 등록 후 반환된 item.id: " + item.getId());

		for (ItemImage image : item.getItemImages()) {
			image.setItemId(item.getId());
			System.out.println("### DEBUG: 이미지에 설정된 itemId: " + image.getItemId());
			dao.addWithImage(image);
		}
	}

	@Override
	public void increaseViews(int id) {
		dao.updateViews(id);
	}

	// 최신 상품 4개 조회
	@Override
	public List<MainItemDTO> getLatestItems() {

		return dao.findLatestItems();
	}

	// 인기 상품 8개 조회
	@Override
	public List<MainItemDTO> getTopPurchasedItems() {

		return dao.findTopPurchasedItems();
	}

	// 카테고리별 상품 개수
	@Override
	public int countItemsByCategory(int categoryId) {
		return dao.countItemsByCategory(categoryId);
	}

	// 검색별 상품 개수
	@Override
	public int countSearchItems(String searchKeyword) {
		return dao.countSearchItems(searchKeyword);
	}

	// 카테고리별 상품 리스트
	@Override
	public List<MainItemDTO> getItemsByCategory(int categoryId, SearchPager pager) {
		return dao.getItemsByCategory(categoryId, pager);
	}

	// 검색별 상품 리스트
	@Override
	public Category getCategoryById(int categoryId) {
		return dao.getCategoryById(categoryId);
	}

	@Override
	public List<MainItemDTO> searchItems(SearchPager pager) {
		return dao.searchItems(pager);

	}

	@Transactional
	@Override
	public boolean deleteImage(int id) {
		// 1. ID로 이미지 정보 조회
		ItemImage image = dao.getImageById(id);

		if (image == null) {
			// 이미지가 없으면 false 반환
			return false;
		}

		// 2. R2에서 파일 삭제
		try {
			amazonS3.deleteObject(BUCKET_NAME, image.getFileName());
		} catch (Exception e) {
			// R2 삭제 실패 시 예외 처리
			e.printStackTrace();
			// 실패했음을 알리고, 트랜잭션을 롤백하기 위해 RuntimeException 발생
			throw new RuntimeException("R2에서 이미지 파일 삭제 실패");
		}

		// 3. 데이터베이스에서 이미지 정보 삭제
		if (dao.deleteImage(id) == 1) {
			return true;
		}

		return false;
	}

}