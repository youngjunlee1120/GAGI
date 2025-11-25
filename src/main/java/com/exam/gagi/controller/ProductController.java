package com.exam.gagi.controller;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import javax.servlet.http.HttpSession;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.amazonaws.AmazonServiceException;
import com.amazonaws.SdkClientException;
import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.PutObjectRequest;
import com.exam.gagi.model.Category;
import com.exam.gagi.model.ItemImage;
import com.exam.gagi.model.Items;
import com.exam.gagi.model.Member;
import com.exam.gagi.pager.MyPagePager;
import com.exam.gagi.service.ProductService;

@Controller
public class ProductController {
	final String path = "product";

	// final String uploadPath = "d:/upload/"; // R2 사용으로 주석 처리

	@Autowired
	ProductService service;

	// R2 연동을 위해 추가
	@Autowired
	private AmazonS3 amazonS3;

	// TODO: 본인의 R2 버킷 이름으로 변경해야 합니다.
	private final String BUCKET_NAME = "gagimarket";

	/**
	 * 페이지네이션 추가
	 * 
	 * @param session
	 * @param model
	 * @param pager
	 * @return 리스트로 이동 by 한수원
	 */
	// 게시글 리스트
	@GetMapping("product/list")
	String list(HttpSession session, Model model, MyPagePager pager) {
		Member loginUser = (Member) session.getAttribute("loginUser");
		if (loginUser == null) {
			System.out.println("로그인 정보가 없습니다. 로그인하세요");
			return "redirect:/login";
		}

		List<Items> list = service.list(loginUser.getId(), pager);

		model.addAttribute("list", list);
		model.addAttribute("pager", pager);
		return path + "/list";
	}

	// 게시글 등록
	@GetMapping("product/add")
	String add(HttpSession session, Items item, Model model) {

		Member loginUser = (Member) session.getAttribute("loginUser");
		if (loginUser == null) {
			System.out.println("로그인 정보가 없습니다. 로그인하세요");
			return "redirect:/login";
		} // 로그인 확인 코드

		List<Category> categories = service.getCategory();
		model.addAttribute("categories", categories);

		model.addAttribute("item", new Items());
		return path + "/add";
	}

	@PostMapping("product/add")
	String add(HttpSession session, Items item, MultipartFile[] uploadFile,
			@RequestParam(value = "mainImageIndex", required = false, defaultValue = "0") int mainImageIndex) {
		System.out.println("title: " + item.getTitle()); // 확인용 로그
		Member loginUser = (Member) session.getAttribute("loginUser");
		if (loginUser == null) {
			System.out.println("로그인 정보가 없습니다. 로그인하세요");
			return "redirect:/login";
		}
		item.setUserId(loginUser.getId());// 로그인 확인

		if (uploadFile != null && uploadFile.length > 0) {

			List<ItemImage> itemImages = new ArrayList<ItemImage>();

			int nowIndex = 0; // 현재 파일 순서를 기억할 변수

			for (MultipartFile file : uploadFile) {

				if (file.isEmpty())

					continue;

				String originalFileName = file.getOriginalFilename();

				String uuid = UUID.randomUUID().toString().replaceAll("-", "");

				String storedFileName = uuid + "_" + originalFileName;

				try {

					// R2에 업로드

					ObjectMetadata metadata = new ObjectMetadata();

					metadata.setContentLength(file.getSize());

					metadata.setContentType(file.getContentType());

					amazonS3.putObject(
							new PutObjectRequest(BUCKET_NAME, storedFileName, file.getInputStream(), metadata));

					ItemImage image = new ItemImage();

					image.setFileName(storedFileName);

					image.setImageUrl(storedFileName);
					image.setUuid(uuid);

					if (nowIndex == mainImageIndex) {

						image.setSortOrder(1);

					} else {

						image.setSortOrder(2);

					}

					itemImages.add(image);

					nowIndex++;

				} catch (AmazonServiceException e) {

					System.err.println("R2 서비스 에러: " + e.getMessage());

					System.err.println("HTTP Status: " + e.getStatusCode() + ", AWS Error Code: " + e.getErrorCode());

					e.printStackTrace();

				} catch (SdkClientException e) {

					System.err.println("R2 클라이언트 에러: " + e.getMessage());

					e.printStackTrace();

				} catch (IllegalStateException | IOException e) { // IOException 추가

					System.err.println("파일 처리 에러: " + e.getMessage());

					e.printStackTrace();

				}

			}

			item.setItemImages(itemImages);

		}
		service.add(item);

		return "redirect:./list";
	}

	// 게시글 삭제
	@PostMapping("product/delete/{id}")
	String delete(@PathVariable("id") int id, @SessionAttribute(name = "loginUser", required = false) Member loginUser,
			RedirectAttributes rttr) {
		// 로그인 확인
		if (loginUser == null) {
			rttr.addFlashAttribute("msg", "로그인이 필요합니다.");
			return "redirect:/login"; // 로그인 페이지로 이동
		}

		// 로그인 사용자 id
		int userId = loginUser.getId();

		try {
			int result = service.delete(id, userId); // Service 호출
			if (result == 0) {
				rttr.addFlashAttribute("msg", "삭제 권한이 없거나 이미 삭제된 상품입니다.");
			} else {
				rttr.addFlashAttribute("msg", "상품이 삭제되었습니다.");
			}
		} catch (Exception e) {
			rttr.addFlashAttribute("msg", "삭제 중 오류가 발생했습니다.");
			e.printStackTrace();
		}

		return "redirect:/product/list";
	}

	// 게시글 수정
	@GetMapping("product/update/{id}")
	String update(@PathVariable("id") int id, Model model,
			@SessionAttribute(name = "loginUser", required = false) Member loginUser, RedirectAttributes rttr) {
		// 로그인 확인
		if (loginUser == null) {
			rttr.addFlashAttribute("msg", "로그인이 필요합니다.");
			return "redirect:/login"; // 로그인 페이지로 이동
		}

		Items item = service.item(id);
		List<ItemImage> itemImages = item.getItemImages();
		for (ItemImage single : itemImages) {
			System.out.println("이미지번호 : " + single.getId() + "/" + "대표이미지:" + single.getSortOrder());
		}

		model.addAttribute("item", item);
		return path + "/update";
	}

	// 게시글 수정(post)
	@PostMapping("product/update/{id}")
	String update(@PathVariable("id") int id, Items item, MultipartFile[] uploadFile,
			@RequestParam(value = "mainImageIndex", required = false) String mainImageIndex,
			@SessionAttribute(name = "loginUser", required = false) Member loginUser, RedirectAttributes rttr) {
		// 로그인 확인
		if (loginUser == null) {
			rttr.addFlashAttribute("msg", "로그인이 필요합니다.");
			return "redirect:/login"; // 로그인 페이지로 이동
		}
		item.setId(id);

		service.update(item, uploadFile, mainImageIndex);

		return "redirect:/product/list";
	}

	@ResponseBody // 이미지 삭제
	@DeleteMapping("product/itemImage/delete/{id}")
	String deleteItemImage(@PathVariable int id) {
		if (service.deleteImage(id))
			return "OK";
		return "FAIL";
	}

	// 상세페이지
	@GetMapping("/product/detail/{id}")
	String detail(@PathVariable int id, Model model, HttpSession session,
			@SessionAttribute(name = "loginUser", required = false) Member loginUser, RedirectAttributes rttr) {
//		// 로그인 확인
//	    if (loginUser == null) {
//	    	rttr.addFlashAttribute("msg", "로그인이 필요합니다.");
//	        return "redirect:/login"; // 로그인 페이지로 이동
//	    }

		// 세션을 이용해 조회수 중복 방지
		String viewedKey = "viewed_" + id;
		Boolean viewed = (Boolean) session.getAttribute(viewedKey);

		if (viewed == null || !viewed) {
			// 처음 본 상품이면 조회수 증가
			service.increaseViews(id);
			session.setAttribute(viewedKey, true); // 조회 기록 저장
		}
		Items item = service.item(id);

		model.addAttribute("item", item);
		model.addAttribute("member", loginUser);
//		System.out.println("loinUserID:"+loginUser.getId());
		return path + "/detail";
	}

}